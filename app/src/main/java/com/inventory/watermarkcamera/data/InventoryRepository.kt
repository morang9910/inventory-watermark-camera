package com.inventory.watermarkcamera.data

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.inventory.watermarkcamera.model.InventoryItem
import com.inventory.watermarkcamera.model.InventoryProject
import com.inventory.watermarkcamera.model.InventorySheet
import com.inventory.watermarkcamera.model.InventoryStatus
import com.inventory.watermarkcamera.model.ProjectPhotoRecord
import com.inventory.watermarkcamera.model.SpecialPhotoType
import com.inventory.watermarkcamera.model.SurplusRecord
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.Deflater
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class ZipExportResult(
    val zipFile: File,
    val exportedPhotoCount: Int,
    val skippedPhotoCount: Int,
    val savedToDownloads: Boolean
)

class InventoryRepository(private val context: Context) {

    private val storageFile: File
        get() = File(context.filesDir, "inventory_projects_v3.json")

    fun loadProjects(): List<InventoryProject> {
        val file = storageFile
        if (!file.exists()) return emptyList()
        return try {
            val root = JSONObject(file.readText(Charsets.UTF_8))
            val projectsArr = root.optJSONArray("projects") ?: return emptyList()
            List(projectsArr.length()) { idx ->
                parseProject(projectsArr.getJSONObject(idx))
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun saveProjects(projects: List<InventoryProject>) {
        val root = JSONObject().apply {
            val arr = JSONArray()
            projects.forEach { arr.put(encodeProject(it)) }
            put("projects", arr)
        }
        storageFile.writeText(root.toString(), Charsets.UTF_8)
    }

    fun exportSheetCsv(project: InventoryProject, sheet: InventorySheet): File {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val ts = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        val safeProj = sanitizeFileName(project.name)
        val safeSheet = sanitizeFileName(sheet.name)
        val outFile = File(exportDir, "盘点结果_${safeProj}_${safeSheet}_${ts}.csv")
        outFile.writeText(buildSheetCsvText(sheet), Charsets.UTF_8)
        return outFile
    }

    fun exportProjectMergedCsv(project: InventoryProject): File {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val ts = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        val safeProj = sanitizeFileName(project.name)
        val outFile = File(exportDir, "项目汇总_${safeProj}_${ts}.csv")
        outFile.writeText(buildMergedCsvText(project), Charsets.UTF_8)
        return outFile
    }

    /**
     * 一键打包导出整个项目：包含汇总 CSV、每个 Sheet 独立结果 CSV、以及项目内的全部盘点水印照片。
     * 同时自动保存一份到系统「下载/盘点水印相机」目录，并返回用于分享的 ZIP 文件。
     */
    fun exportProjectZip(
        project: InventoryProject,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }
    ): ZipExportResult {
        val exportDir = File(context.cacheDir, "exports").apply { mkdirs() }
        exportDir.listFiles()?.filter { it.extension.equals("zip", ignoreCase = true) }?.forEach {
            it.delete()
        }

        val ts = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date())
        val safeProj = sanitizeFileName(project.name)
        val zipFileName = "盘点打包_${safeProj}_${ts}.zip"
        val outZip = File(exportDir, zipFileName)

        var exportedPhotos = 0
        var skippedPhotos = 0
        val usedEntryNames = mutableSetOf<String>()

        ZipOutputStream(BufferedOutputStream(FileOutputStream(outZip))).use { zos ->
            zos.setLevel(Deflater.DEFAULT_COMPRESSION)
            if (project.sheets.isNotEmpty() || project.surplusRecords.isNotEmpty()) {
                putTextEntry(zos, "项目汇总_${safeProj}.csv", buildMergedCsvText(project))
                project.sheets.forEachIndexed { idx, sheet ->
                    val safeSheet = sanitizeFileName(sheet.name)
                    val entryPath = "各表结果/${(idx + 1).toString().padStart(2, '0')}_${safeSheet}.csv"
                    putTextEntry(zos, entryPath, buildSheetCsvText(sheet))
                }
                if (project.surplusRecords.isNotEmpty()) {
                    putTextEntry(zos, "各表结果/表外盘盈清单.csv", buildSurplusCsvText(project.surplusRecords))
                }
            }

            // JPEG 本身已压缩，使用无压缩直存大幅提升打包速度
            zos.setLevel(Deflater.NO_COMPRESSION)
            val totalPhotos = project.photos.size
            val buffer = ByteArray(16 * 1024)
            project.photos.forEachIndexed { idx, record ->
                onProgress(idx + 1, totalPhotos)
                val folder = sanitizeFileName(
                    record.specialType?.folderName
                        ?: record.sheetName.ifBlank { "盘点照片" }
                )
                val baseName = record.fileName.ifBlank { "photo_${idx + 1}.jpg" }
                var entryName = "盘点照片/$folder/$baseName"
                var dup = 1
                while (entryName in usedEntryNames) {
                    val stem = baseName.substringBeforeLast('.')
                    val ext = baseName.substringAfterLast('.', "jpg")
                    entryName = "盘点照片/$folder/${stem}_$dup.$ext"
                    dup++
                }
                usedEntryNames.add(entryName)

                val ok = try {
                    val uri = Uri.parse(record.uriString)
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        zos.putNextEntry(ZipEntry(entryName))
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            zos.write(buffer, 0, read)
                        }
                        zos.closeEntry()
                        true
                    } ?: false
                } catch (_: Exception) {
                    false
                }

                if (ok) exportedPhotos++ else skippedPhotos++
            }
        }

        val savedToDownloads = copyZipToDownloads(outZip, zipFileName)
        return ZipExportResult(
            zipFile = outZip,
            exportedPhotoCount = exportedPhotos,
            skippedPhotoCount = skippedPhotos,
            savedToDownloads = savedToDownloads
        )
    }

    private fun putTextEntry(zos: ZipOutputStream, entryName: String, content: String) {
        zos.putNextEntry(ZipEntry(entryName))
        zos.write(content.toByteArray(Charsets.UTF_8))
        zos.closeEntry()
    }

    internal fun buildSheetCsvText(sheet: InventorySheet): String {
        val timeFormatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA)
        val sb = StringBuilder().append('\uFEFF')
        val exportHeaders = sheet.headers + listOf(
            "是否已盘",
            "盘点状态",
            "照片张数",
            "盘点时间",
            "盘点地点",
            "盘点备注",
            "照片文件名"
        )
        sb.append(exportHeaders.joinToString(",") { escapeCsv(it) }).append("\r\n")
        sheet.items.forEach { item ->
            val baseCols = List(sheet.headers.size) { col -> item.cellAt(col) }
            val extraCols = listOf(
                if (item.isEffectivelyCounted) "已盘" else "未盘",
                item.status?.label.orEmpty(),
                item.photoCount.toString(),
                item.countedTimeMillis?.let { timeFormatter.format(Date(it)) }.orEmpty(),
                item.countedAddress,
                item.countedRemark,
                item.photoFileNames.joinToString("; ")
            )
            sb.append((baseCols + extraCols).joinToString(",") { escapeCsv(it) }).append("\r\n")
        }
        return sb.toString()
    }

    internal fun buildMergedCsvText(project: InventoryProject): String {
        val timeFormatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA)
        val sb = StringBuilder().append('\uFEFF')
        val exportHeaders = listOf(
            "所属工作表",
            "原表行号",
            "物品名称",
            "定位列",
            "水印展示信息",
            "是否已盘",
            "盘点状态",
            "照片张数",
            "盘点时间",
            "盘点地点",
            "盘点备注",
            "照片文件名"
        )
        sb.append(exportHeaders.joinToString(",") { escapeCsv(it) }).append("\r\n")
        project.sheets.forEach { sheet ->
            sheet.items.forEach { item ->
                val wmSummary = item.watermarkFieldPairs(sheet.headers, sheet.watermarkCols)
                    .joinToString(" | ") { "${it.first}:${it.second}" }
                val cols = listOf(
                    sheet.name,
                    item.rowIndex.toString(),
                    item.joinedNameText(sheet.effectiveNameCols),
                    item.cellAt(sheet.prefixCol),
                    wmSummary,
                    if (item.isEffectivelyCounted) "已盘" else "未盘",
                    item.status?.label.orEmpty(),
                    item.photoCount.toString(),
                    item.countedTimeMillis?.let { timeFormatter.format(Date(it)) }.orEmpty(),
                    item.countedAddress,
                    item.countedRemark,
                    item.photoFileNames.joinToString("; ")
                )
                sb.append(cols.joinToString(",") { escapeCsv(it) }).append("\r\n")
            }
        }
        project.surplusRecords.forEachIndexed { idx, rec ->
            val cols = listOf(
                "表外盘盈",
                "盈${idx + 1}",
                rec.itemName,
                "数量:${rec.quantity}",
                "表外盘盈 | 数量:${rec.quantity}",
                "已盘",
                InventoryStatus.SURPLUS.label,
                rec.photoFileNames.size.toString(),
                timeFormatter.format(Date(rec.timestampMillis)),
                rec.address,
                rec.remark,
                rec.photoFileNames.joinToString("; ")
            )
            sb.append(cols.joinToString(",") { escapeCsv(it) }).append("\r\n")
        }
        return sb.toString()
    }

    internal fun buildSurplusCsvText(records: List<SurplusRecord>): String {
        val timeFormatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA)
        val sb = StringBuilder().append('\uFEFF')
        val headers = listOf("序号", "盘盈物品名称", "数量", "盘点状态", "照片张数", "登记时间", "地点", "备注", "照片文件名")
        sb.append(headers.joinToString(",") { escapeCsv(it) }).append("\r\n")
        records.forEachIndexed { idx, rec ->
            val cols = listOf(
                (idx + 1).toString(),
                rec.itemName,
                rec.quantity,
                InventoryStatus.SURPLUS.label,
                rec.photoFileNames.size.toString(),
                timeFormatter.format(Date(rec.timestampMillis)),
                rec.address,
                rec.remark,
                rec.photoFileNames.joinToString("; ")
            )
            sb.append(cols.joinToString(",") { escapeCsv(it) }).append("\r\n")
        }
        return sb.toString()
    }

    private fun copyZipToDownloads(sourceZip: File, fileName: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        return try {
            val resolver = context.contentResolver
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "application/zip")
                put(
                    MediaStore.Downloads.RELATIVE_PATH,
                    "${Environment.DIRECTORY_DOWNLOADS}/盘点水印相机"
                )
                put(MediaStore.Downloads.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: return false
            resolver.openOutputStream(uri)?.use { out ->
                FileInputStream(sourceZip).use { input ->
                    input.copyTo(out)
                }
            } ?: return false
            resolver.update(uri, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun parseProject(obj: JSONObject): InventoryProject {
        val sheetsArr = obj.optJSONArray("sheets") ?: JSONArray()
        val sheets = List(sheetsArr.length()) { parseSheet(sheetsArr.getJSONObject(it)) }

        val surplusArr = obj.optJSONArray("surplusRecords") ?: JSONArray()
        val surplusRecords = List(surplusArr.length()) { parseSurplus(surplusArr.getJSONObject(it)) }

        val photosArr = obj.optJSONArray("photos") ?: JSONArray()
        val photos = List(photosArr.length()) { parsePhoto(photosArr.getJSONObject(it)) }

        return InventoryProject(
            id = obj.optString("id"),
            name = obj.optString("name", "未命名项目"),
            operatorName = obj.optString("operatorName", ""),
            createdAtMillis = obj.optLong("createdAtMillis", System.currentTimeMillis()),
            sheets = sheets,
            surplusRecords = surplusRecords,
            photos = photos
        )
    }

    private fun encodeProject(project: InventoryProject): JSONObject {
        return JSONObject().apply {
            put("id", project.id)
            put("name", project.name)
            put("operatorName", project.operatorName)
            put("createdAtMillis", project.createdAtMillis)
            put("sheets", JSONArray().apply { project.sheets.forEach { put(encodeSheet(it)) } })
            put("surplusRecords", JSONArray().apply { project.surplusRecords.forEach { put(encodeSurplus(it)) } })
            put("photos", JSONArray().apply { project.photos.forEach { put(encodePhoto(it)) } })
        }
    }

    private fun parseSurplus(obj: JSONObject): SurplusRecord {
        val photosArr = obj.optJSONArray("photoFileNames") ?: JSONArray()
        return SurplusRecord(
            id = obj.optString("id"),
            itemName = obj.optString("itemName", ""),
            quantity = obj.optString("quantity", "1"),
            remark = obj.optString("remark", ""),
            address = obj.optString("address", ""),
            timestampMillis = obj.optLong("timestampMillis", System.currentTimeMillis()),
            photoFileNames = List(photosArr.length()) { photosArr.optString(it) }
        )
    }

    private fun encodeSurplus(rec: SurplusRecord): JSONObject {
        return JSONObject().apply {
            put("id", rec.id)
            put("itemName", rec.itemName)
            put("quantity", rec.quantity)
            put("remark", rec.remark)
            put("address", rec.address)
            put("timestampMillis", rec.timestampMillis)
            put("photoFileNames", JSONArray(rec.photoFileNames))
        }
    }

    private fun parseSheet(obj: JSONObject): InventorySheet {
        val headersArr = obj.optJSONArray("headers") ?: JSONArray()
        val headers = List(headersArr.length()) { headersArr.optString(it) }

        val wmColsArr = obj.optJSONArray("watermarkCols") ?: JSONArray()
        val wmCols = List(wmColsArr.length()) { wmColsArr.optInt(it) }

        val itemsArr = obj.optJSONArray("items") ?: JSONArray()
        val items = List(itemsArr.length()) { parseItem(itemsArr.getJSONObject(it), it + 1) }

        val nameCol = obj.optInt("nameCol", 0)
        val nameColsArr = obj.optJSONArray("nameCols")
        val nameCols = if (nameColsArr != null && nameColsArr.length() > 0) {
            List(nameColsArr.length()) { nameColsArr.optInt(it) }.distinct()
        } else {
            listOf(nameCol)
        }
        val prefixCol = obj.optInt("prefixCol", -1)
        // 兼容旧版已保存的盘点表：如果未记录 quantityCol，自动按表头识别一次数量列
        val quantityCol = if (obj.has("quantityCol")) {
            obj.optInt("quantityCol", -1)
        } else {
            InventoryFileParser.detectQuantityColumn(headers, (nameCols + prefixCol).toSet())
        }

        return InventorySheet(
            id = obj.optString("id"),
            name = obj.optString("name", "盘点表"),
            sourceFileName = obj.optString("sourceFileName", ""),
            headers = headers,
            nameCol = nameCols.firstOrNull() ?: nameCol,
            nameCols = nameCols,
            prefixCol = prefixCol,
            quantityCol = quantityCol,
            watermarkCols = wmCols.ifEmpty { listOf(0) },
            items = items,
            importedAtMillis = obj.optLong("importedAtMillis", System.currentTimeMillis())
        )
    }

    private fun encodeSheet(sheet: InventorySheet): JSONObject {
        return JSONObject().apply {
            put("id", sheet.id)
            put("name", sheet.name)
            put("sourceFileName", sheet.sourceFileName)
            put("headers", JSONArray(sheet.headers))
            put("nameCol", sheet.effectiveNameCols.firstOrNull() ?: sheet.nameCol)
            put("nameCols", JSONArray(sheet.effectiveNameCols))
            put("prefixCol", sheet.prefixCol)
            put("quantityCol", sheet.quantityCol)
            put("watermarkCols", JSONArray(sheet.watermarkCols))
            put("importedAtMillis", sheet.importedAtMillis)
            put("items", JSONArray().apply { sheet.items.forEach { put(encodeItem(it)) } })
        }
    }

    private fun parseItem(obj: JSONObject, fallbackRow: Int): InventoryItem {
        val colsArr = obj.optJSONArray("originalColumns") ?: JSONArray()
        val photosArr = obj.optJSONArray("photoFileNames") ?: JSONArray()
        val status = obj.optString("status", "").takeIf { it.isNotEmpty() }?.let {
            try {
                InventoryStatus.valueOf(it)
            } catch (_: Exception) {
                null
            }
        }
        val photos = List(photosArr.length()) { photosArr.optString(it) }.filter { it.isNotBlank() }
        val isCounted = obj.optBoolean("counted", false) || photos.isNotEmpty()
        val effectiveStatus = status ?: if (photos.isNotEmpty()) InventoryStatus.IN_STOCK else null
        return InventoryItem(
            id = obj.optString("id"),
            rowIndex = obj.optInt("rowIndex", fallbackRow),
            originalColumns = List(colsArr.length()) { colsArr.optString(it) },
            counted = isCounted,
            status = effectiveStatus,
            countedTimeMillis = if (obj.has("countedTimeMillis") && !obj.isNull("countedTimeMillis")) {
                obj.optLong("countedTimeMillis")
            } else {
                null
            },
            countedAddress = obj.optString("countedAddress", ""),
            countedRemark = obj.optString("countedRemark", ""),
            photoFileNames = photos
        )
    }

    private fun encodeItem(item: InventoryItem): JSONObject {
        return JSONObject().apply {
            put("id", item.id)
            put("rowIndex", item.rowIndex)
            put("originalColumns", JSONArray(item.originalColumns))
            put("counted", item.isEffectivelyCounted)
            put("status", item.status?.name ?: "")
            if (item.countedTimeMillis != null) {
                put("countedTimeMillis", item.countedTimeMillis)
            } else {
                put("countedTimeMillis", JSONObject.NULL)
            }
            put("countedAddress", item.countedAddress)
            put("countedRemark", item.countedRemark)
            put("photoFileNames", JSONArray(item.photoFileNames))
        }
    }

    private fun parsePhoto(obj: JSONObject): ProjectPhotoRecord {
        val status = obj.optString("status", "").takeIf { it.isNotEmpty() }?.let {
            try {
                InventoryStatus.valueOf(it)
            } catch (_: Exception) {
                null
            }
        }
        val specialType = obj.optString("specialType", "").takeIf { it.isNotEmpty() }?.let {
            try {
                SpecialPhotoType.valueOf(it)
            } catch (_: Exception) {
                null
            }
        }
        return ProjectPhotoRecord(
            id = obj.optString("id"),
            uriString = obj.optString("uriString", ""),
            fileName = obj.optString("fileName", ""),
            sheetId = obj.optString("sheetId", "").takeIf { it.isNotEmpty() },
            sheetName = obj.optString("sheetName", ""),
            itemId = obj.optString("itemId", "").takeIf { it.isNotEmpty() },
            itemLabel = obj.optString("itemLabel", ""),
            status = status,
            specialType = specialType,
            timestampMillis = obj.optLong("timestampMillis", System.currentTimeMillis()),
            address = obj.optString("address", ""),
            remark = obj.optString("remark", "")
        )
    }

    private fun encodePhoto(photo: ProjectPhotoRecord): JSONObject {
        return JSONObject().apply {
            put("id", photo.id)
            put("uriString", photo.uriString)
            put("fileName", photo.fileName)
            put("sheetId", photo.sheetId ?: "")
            put("sheetName", photo.sheetName)
            put("itemId", photo.itemId ?: "")
            put("itemLabel", photo.itemLabel)
            put("status", photo.status?.name ?: "")
            put("specialType", photo.specialType?.name ?: "")
            put("timestampMillis", photo.timestampMillis)
            put("address", photo.address)
            put("remark", photo.remark)
        }
    }

    private fun sanitizeFileName(raw: String): String {
        return raw.trim().replace(Regex("[^A-Za-z0-9\\u4e00-\\u9fa5_-]"), "_").take(24)
            .ifBlank { "盘点" }
    }

    private fun escapeCsv(value: String): String {
        val needsQuotes = value.contains(',') || value.contains('"') ||
            value.contains('\n') || value.contains('\r')
        return if (needsQuotes) "\"${value.replace("\"", "\"\"")}\"" else value
    }
}
