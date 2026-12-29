package com.inventory.watermarkcamera.watermark

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.exifinterface.media.ExifInterface
import com.inventory.watermarkcamera.model.InventoryItem
import com.inventory.watermarkcamera.model.InventoryProject
import com.inventory.watermarkcamera.model.InventorySheet
import com.inventory.watermarkcamera.model.LocationState
import com.inventory.watermarkcamera.model.SpecialPhotoType
import com.inventory.watermarkcamera.model.WatermarkConfig
import com.inventory.watermarkcamera.model.WatermarkPosition
import com.inventory.watermarkcamera.model.WatermarkStyle
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SavedPhotoResult(
    val uri: Uri,
    val fileName: String
)

object WatermarkRenderer {

    private const val ROOT_ALBUM_DIR = "盘点水印相机"

    fun renderAndSave(
        context: Context,
        rawPhotoFile: File,
        config: WatermarkConfig,
        locationState: LocationState,
        captureTimeMillis: Long,
        activeProject: InventoryProject? = null,
        activeSheet: InventorySheet? = null,
        activeItem: InventoryItem? = null,
        multiShotIndex: Int? = null,
        multiShotTarget: Int? = null,
        specialType: SpecialPhotoType? = null,
        specialLabel: String = "",
        specialQuantity: String = ""
    ): SavedPhotoResult {
        val decoded = BitmapFactory.decodeFile(rawPhotoFile.absolutePath)
            ?: throw IllegalStateException("无法读取拍摄的图像文件")

        val upright = applyExifOrientation(decoded, rawPhotoFile.absolutePath)
        if (upright !== decoded) {
            decoded.recycle()
        }

        val mutable = if (upright.isMutable && upright.config == Bitmap.Config.ARGB_8888) {
            upright
        } else {
            upright.copy(Bitmap.Config.ARGB_8888, true).also {
                upright.recycle()
            }
        }

        try {
            drawWatermark(
                bitmap = mutable,
                config = config,
                locationState = locationState,
                captureTimeMillis = captureTimeMillis,
                activeProject = activeProject,
                activeSheet = activeSheet,
                activeItem = activeItem,
                multiShotIndex = multiShotIndex,
                multiShotTarget = multiShotTarget,
                specialType = specialType,
                specialLabel = specialLabel,
                specialQuantity = specialQuantity
            )
            val fileName = buildOutputFileName(
                config = config,
                timeMillis = captureTimeMillis,
                activeSheet = activeSheet,
                activeItem = activeItem,
                multiShotIndex = multiShotIndex,
                multiShotTarget = multiShotTarget,
                specialType = specialType,
                specialLabel = specialLabel
            )
            val subFolder = activeProject?.name?.let { sanitizeFolderName(it) }
            val uri = saveToGallery(context, mutable, fileName, subFolder)
            return SavedPhotoResult(uri = uri, fileName = fileName)
        } finally {
            if (!mutable.isRecycled) {
                mutable.recycle()
            }
        }
    }

    private fun applyExifOrientation(bitmap: Bitmap, path: String): Bitmap {
        val orientation = try {
            ExifInterface(path).getAttributeInt(
                ExifInterface.TAG_ORIENTATION,
                ExifInterface.ORIENTATION_NORMAL
            )
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }

        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun drawWatermark(
        bitmap: Bitmap,
        config: WatermarkConfig,
        locationState: LocationState,
        captureTimeMillis: Long,
        activeProject: InventoryProject?,
        activeSheet: InventorySheet?,
        activeItem: InventoryItem?,
        multiShotIndex: Int?,
        multiShotTarget: Int?,
        specialType: SpecialPhotoType?,
        specialLabel: String,
        specialQuantity: String
    ) {
        val lines = config.buildWatermarkLines(
            timeMillis = captureTimeMillis,
            locationState = locationState,
            activeProject = activeProject,
            activeSheet = activeSheet,
            activeItem = activeItem,
            multiShotIndex = multiShotIndex,
            multiShotTarget = multiShotTarget,
            specialType = specialType,
            specialLabel = specialLabel,
            specialQuantity = specialQuantity
        )
        val titleText = config.effectiveTitle(activeProject, activeSheet, specialType)
        val hasTitle = config.showTitle && titleText.isNotBlank()
        if (!hasTitle && lines.isEmpty()) return

        val canvas = Canvas(bitmap)
        val width = bitmap.width.toFloat()
        val height = bitmap.height.toFloat()
        val isLandscape = width > height
        val unit = minOf(width, height) / 360f
        val scale = config.fontScale.coerceIn(0.6f, 1.6f)

        val margin = 14f * unit
        val padH = 11f * unit
        val padV = 9f * unit
        val cornerRadius = 8f * unit
        val accentWidth = 3.5f * unit
        val lineSpacing = 4f * unit

        val baseMaxWidth = if (isLandscape) 355f * unit else 305f * unit
        val maxBoxWidth = (width - margin * 2f).coerceAtMost(baseMaxWidth * maxOf(1f, scale * 0.92f))
        val accentExtra = if (config.style == WatermarkStyle.CARD) accentWidth + 7f * unit else 0f
        val maxContentWidth = (maxBoxWidth - padH * 2f - accentExtra).coerceAtLeast(100f * unit)

        val accentInt = config.accentColor.argb.toInt()
        val isMinimal = config.style == WatermarkStyle.MINIMAL
        val shadowRadius = if (isMinimal) 3.5f * unit else 1.5f * unit

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 14.5f * unit * scale
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setShadowLayer(shadowRadius, 0f, 1f * unit, Color.argb(180, 0, 0, 0))
        }

        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(245, 255, 255, 255)
            textSize = 11.2f * unit * scale
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
            setShadowLayer(shadowRadius, 0f, 1f * unit, Color.argb(175, 0, 0, 0))
        }

        val titleLayout = if (hasTitle) {
            buildStaticLayout(titleText, titlePaint, maxContentWidth.toInt())
        } else {
            null
        }

        val lineLayouts = lines.map { line ->
            buildStaticLayout("${line.label}：${line.value}", bodyPaint, maxContentWidth.toInt())
        }

        var measuredContentWidth = 0f
        titleLayout?.let { measuredContentWidth = maxOf(measuredContentWidth, maxLineWidth(it)) }
        lineLayouts.forEach { measuredContentWidth = maxOf(measuredContentWidth, maxLineWidth(it)) }

        val boxWidth = (measuredContentWidth + padH * 2f + accentExtra)
            .coerceIn(130f * unit, maxBoxWidth)

        val headerHeight = if (config.style == WatermarkStyle.BANNER) {
            val h = titleLayout?.height?.toFloat() ?: (16f * unit * scale)
            h + padV * 1.4f
        } else {
            0f
        }

        var bodyHeight = 0f
        if (config.style != WatermarkStyle.BANNER && titleLayout != null) {
            bodyHeight += titleLayout.height.toFloat()
            if (lineLayouts.isNotEmpty()) bodyHeight += 6f * unit
        }
        lineLayouts.forEachIndexed { idx, layout ->
            bodyHeight += layout.height.toFloat()
            if (idx < lineLayouts.lastIndex) bodyHeight += lineSpacing
        }

        val totalHeight = when (config.style) {
            WatermarkStyle.BANNER -> headerHeight + bodyHeight + padV * 2f
            else -> bodyHeight + padV * 2f
        }

        val left = when (config.position) {
            WatermarkPosition.BOTTOM_LEFT, WatermarkPosition.TOP_LEFT -> margin
            WatermarkPosition.BOTTOM_RIGHT, WatermarkPosition.TOP_RIGHT -> width - margin - boxWidth
        }
        val top = when (config.position) {
            WatermarkPosition.TOP_LEFT, WatermarkPosition.TOP_RIGHT -> margin
            WatermarkPosition.BOTTOM_LEFT, WatermarkPosition.BOTTOM_RIGHT -> height - margin - totalHeight
        }
        val boxRect = RectF(left, top, left + boxWidth, top + totalHeight)

        val bgAlphaInt = (config.bgAlpha.coerceIn(0f, 0.85f) * 255f).toInt()
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(bgAlphaInt, 12, 16, 24)
            style = Paint.Style.FILL
        }
        val accentPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = accentInt
            style = Paint.Style.FILL
        }

        when (config.style) {
            WatermarkStyle.CARD -> {
                if (bgAlphaInt > 0) canvas.drawRoundRect(boxRect, cornerRadius, cornerRadius, bgPaint)
                val barRect = RectF(
                    left + padH * 0.65f,
                    top + padV * 0.9f,
                    left + padH * 0.65f + accentWidth,
                    top + totalHeight - padV * 0.9f
                )
                canvas.drawRoundRect(barRect, accentWidth / 2f, accentWidth / 2f, accentPaint)

                val textX = left + padH + accentExtra
                var cursorY = top + padV
                titleLayout?.let {
                    drawLayout(canvas, it, textX, cursorY)
                    cursorY += it.height + 6f * unit
                }
                lineLayouts.forEachIndexed { idx, layout ->
                    drawLayout(canvas, layout, textX, cursorY)
                    cursorY += layout.height + if (idx < lineLayouts.lastIndex) lineSpacing else 0f
                }
            }

            WatermarkStyle.BANNER -> {
                val saveCount = canvas.save()
                val clipPath = android.graphics.Path().apply {
                    addRoundRect(boxRect, cornerRadius, cornerRadius, android.graphics.Path.Direction.CW)
                }
                canvas.clipPath(clipPath)

                if (bgAlphaInt > 0) canvas.drawRect(boxRect, bgPaint)
                val bannerRect = RectF(left, top, left + boxWidth, top + headerHeight)
                canvas.drawRect(bannerRect, accentPaint)

                val textX = left + padH
                val bannerTitle = titleLayout ?: buildStaticLayout("盘点记录", titlePaint, maxContentWidth.toInt())
                val titleY = top + (headerHeight - bannerTitle.height) / 2f
                drawLayout(canvas, bannerTitle, textX, titleY)

                var cursorY = top + headerHeight + padV
                lineLayouts.forEachIndexed { idx, layout ->
                    drawLayout(canvas, layout, textX, cursorY)
                    cursorY += layout.height + if (idx < lineLayouts.lastIndex) lineSpacing else 0f
                }
                canvas.restoreToCount(saveCount)
            }

            WatermarkStyle.MINIMAL -> {
                val textX = left + padH * 0.5f
                var cursorY = top + padV * 0.6f
                titleLayout?.let {
                    val dotRadius = 3.5f * unit
                    canvas.drawCircle(textX + dotRadius, cursorY + it.height / 2f, dotRadius, accentPaint)
                    drawLayout(canvas, it, textX + dotRadius * 2.8f, cursorY)
                    cursorY += it.height + 5f * unit
                }
                lineLayouts.forEachIndexed { idx, layout ->
                    drawLayout(canvas, layout, textX, cursorY)
                    cursorY += layout.height + if (idx < lineLayouts.lastIndex) lineSpacing else 0f
                }
            }
        }
    }

    private fun buildStaticLayout(text: String, paint: TextPaint, width: Int): StaticLayout {
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, width.coerceAtLeast(1))
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, 1.15f)
            .setIncludePad(false)
            .build()
    }

    private fun maxLineWidth(layout: StaticLayout): Float {
        var max = 0f
        for (i in 0 until layout.lineCount) {
            max = maxOf(max, layout.getLineWidth(i))
        }
        return max
    }

    private fun drawLayout(canvas: Canvas, layout: StaticLayout, x: Float, y: Float) {
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun buildOutputFileName(
        config: WatermarkConfig,
        timeMillis: Long,
        activeSheet: InventorySheet?,
        activeItem: InventoryItem?,
        multiShotIndex: Int?,
        multiShotTarget: Int?,
        specialType: SpecialPhotoType?,
        specialLabel: String
    ): String {
        val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(timeMillis))
        val cleanRegex = Regex("[^A-Za-z0-9\\u4e00-\\u9fa5_-]")

        if (specialType != null) {
            val typePart = specialType.label.replace(cleanRegex, "")
            val customPart = specialLabel.trim().replace(cleanRegex, "").take(18)
            val parts = listOf("WM", ts, typePart, customPart).filter { it.isNotEmpty() }
            return "${parts.joinToString("_")}.jpg"
        }

        val prefixPart = when {
            activeSheet != null && activeItem != null ->
                activeItem.cellAt(activeSheet.prefixCol).replace(cleanRegex, "").take(16)
            config.autoIncrementEnabled ->
                config.formattedNumber().replace(cleanRegex, "").take(16)
            else -> ""
        }
        val itemPart = when {
            activeSheet != null && activeItem != null ->
                activeItem.joinedNameText(activeSheet.effectiveNameCols).replace(cleanRegex, "").take(22)
            else -> config.freeItemName.trim().replace(cleanRegex, "").take(18)
        }
        val shotPart = when {
            multiShotIndex != null && multiShotTarget != null && multiShotTarget > 1 ->
                "${multiShotIndex}of${multiShotTarget}"
            multiShotIndex != null && multiShotIndex >= 1 ->
                "p${multiShotIndex}"
            else -> ""
        }
        val statusPart = if (config.showStatus) config.currentStatus.label.replace(cleanRegex, "") else ""
        val parts = listOf("WM", ts, prefixPart, itemPart, shotPart, statusPart).filter { it.isNotEmpty() }
        return "${parts.joinToString("_")}.jpg"
    }

    private fun sanitizeFolderName(raw: String): String {
        return raw.trim().replace(Regex("[^A-Za-z0-9\\u4e00-\\u9fa5_-]"), "_").take(24)
            .ifBlank { "默认项目" }
    }

    private fun saveToGallery(
        context: Context,
        bitmap: Bitmap,
        fileName: String,
        projectSubFolder: String?
    ): Uri {
        val resolver = context.contentResolver
        val relativeDir = if (!projectSubFolder.isNullOrBlank()) {
            "${Environment.DIRECTORY_PICTURES}/$ROOT_ALBUM_DIR/$projectSubFolder"
        } else {
            "${Environment.DIRECTORY_PICTURES}/$ROOT_ALBUM_DIR"
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                put(MediaStore.Images.Media.RELATIVE_PATH, relativeDir)
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IllegalStateException("无法创建相册文件")
            try {
                resolver.openOutputStream(uri)?.use { out ->
                    if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 94, out)) {
                        throw IllegalStateException("图片压缩写入失败")
                    }
                } ?: throw IllegalStateException("无法打开相册输出流")

                val doneValues = ContentValues().apply {
                    put(MediaStore.Images.Media.IS_PENDING, 0)
                }
                resolver.update(uri, doneValues, null, null)
                return uri
            } catch (e: Exception) {
                resolver.delete(uri, null, null)
                throw e
            }
        } else {
            @Suppress("DEPRECATION")
            val picturesDir = Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_PICTURES
            )
            val baseDir = File(picturesDir, ROOT_ALBUM_DIR)
            val targetDir = if (!projectSubFolder.isNullOrBlank()) {
                File(baseDir, projectSubFolder)
            } else {
                baseDir
            }.apply { mkdirs() }
            val targetFile = File(targetDir, fileName)
            FileOutputStream(targetFile).use { out ->
                if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 94, out)) {
                    throw IllegalStateException("图片保存失败")
                }
            }
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg")
                @Suppress("DEPRECATION")
                put(MediaStore.Images.Media.DATA, targetFile.absolutePath)
            }
            return resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: Uri.fromFile(targetFile)
        }
    }
}
