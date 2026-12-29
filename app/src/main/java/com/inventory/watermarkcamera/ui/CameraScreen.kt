package com.inventory.watermarkcamera.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.view.OrientationEventListener
import android.view.Surface
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.BurstMode
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.FlashAuto
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.inventory.watermarkcamera.model.InventoryItem
import com.inventory.watermarkcamera.model.InventoryProject
import com.inventory.watermarkcamera.model.InventorySheet
import com.inventory.watermarkcamera.model.InventoryStatus
import com.inventory.watermarkcamera.model.SpecialPhotoType
import com.inventory.watermarkcamera.model.WatermarkPosition
import com.inventory.watermarkcamera.ui.components.InventoryPickerSheet
import com.inventory.watermarkcamera.ui.components.QuickEditSheet
import com.inventory.watermarkcamera.ui.components.QuickRemarkSheet
import com.inventory.watermarkcamera.ui.components.SettingsSheet
import com.inventory.watermarkcamera.ui.components.WatermarkOverlay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

private data class SpecialDialogRequest(
    val type: SpecialPhotoType,
    val initialLabel: String = "",
    val initialQty: String = "1",
    val titleOverride: String? = null
)

@Composable
fun CameraScreen(
    viewModel: WatermarkViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val config by viewModel.config.collectAsState()
    val activeProject by viewModel.activeProject.collectAsState()
    val activeSheet by viewModel.activeSheet.collectAsState()
    val activeItem by viewModel.activeItem.collectAsState()
    val activeSpecialType by viewModel.activeSpecialType.collectAsState()
    val specialPhotoLabel by viewModel.specialPhotoLabel.collectAsState()
    val specialSurplusQuantity by viewModel.specialSurplusQuantity.collectAsState()
    val isParsingFile by viewModel.isParsingFile.collectAsState()
    val locationState by viewModel.locationState.collectAsState()
    val currentTimeMillis by viewModel.currentTimeMillis.collectAsState()
    val isCapturing by viewModel.isCapturing.collectAsState()
    val lastSavedUri by viewModel.lastSavedUri.collectAsState()
    val multiShotOverride by viewModel.multiShotOverride.collectAsState()
    val freeMultiShotCount by viewModel.freeMultiShotCount.collectAsState()

    val targetQty = remember(activeSheet, activeItem) {
        val sheet = activeSheet
        val item = activeItem
        if (sheet != null && item != null) {
            item.expectedQuantity(sheet.quantityCol)
        } else {
            1
        }
    }
    val takenCount = activeItem?.photoFileNames?.size ?: freeMultiShotCount
    // 数量 > 1 时默认落在连拍，用户可随时点切「单拍」；数量 = 1 默认单拍，可点切「多拍」
    val isMultiShotActive = multiShotOverride ?: (targetQty > 1)
    val previewShotIndex: Int? = when {
        !isMultiShotActive -> null
        activeItem != null -> takenCount + 1
        else -> freeMultiShotCount + 1
    }
    val previewShotTarget: Int? = null

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        hasCameraPermission = result[Manifest.permission.CAMERA] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
        hasLocationPermission = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (hasLocationPermission) viewModel.startLocationTracking()
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        val projId = activeProject?.id
        if (uri != null && projId != null) {
            viewModel.parseInventoryFileForProject(projId, uri)
        }
    }

    val launchImportInCamera: (() -> Unit)? = activeProject?.let {
        {
            filePickerLauncher.launch(
                arrayOf(
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                    "application/vnd.ms-excel",
                    "text/csv",
                    "text/comma-separated-values",
                    "text/plain",
                    "*/*"
                )
            )
        }
    }

    LaunchedEffect(Unit) {
        val needed = buildList {
            if (!hasCameraPermission) add(Manifest.permission.CAMERA)
            if (!hasLocationPermission) {
                add(Manifest.permission.ACCESS_FINE_LOCATION)
                add(Manifest.permission.ACCESS_COARSE_LOCATION)
            }
            if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
            }
        }
        if (needed.isNotEmpty()) {
            permissionLauncher.launch(needed.toTypedArray())
        } else {
            viewModel.startLocationTracking()
        }
    }

    DisposableEffect(lifecycleOwner, hasLocationPermission) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> if (hasLocationPermission) viewModel.startLocationTracking()
                Lifecycle.Event.ON_PAUSE -> viewModel.stopLocationTracking()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var showInventoryPicker by remember { mutableStateOf(false) }
    var showQuickRemark by remember { mutableStateOf(false) }
    var showQuickEdit by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var specialDialogRequest by remember { mutableStateOf<SpecialDialogRequest?>(null) }
    var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
    var flashMode by remember { mutableIntStateOf(ImageCapture.FLASH_MODE_AUTO) }
    var showShutterFlash by remember { mutableStateOf(false) }
    var focusPoint by remember { mutableStateOf<Offset?>(null) }
    var zoomRatio by remember { mutableFloatStateOf(1f) }
    var deviceRotation by remember { mutableIntStateOf(Surface.ROTATION_0) }

    // 监听手机物理方向（横拍/竖拍自动旋转水印并同步 CameraX 照片方向，锁竖屏也生效）
    DisposableEffect(context) {
        val listener = object : OrientationEventListener(context) {
            override fun onOrientationChanged(orientation: Int) {
                if (orientation == ORIENTATION_UNKNOWN) return
                val next = mapSensorAngleToSurfaceRotation(orientation, deviceRotation)
                if (next != deviceRotation) {
                    deviceRotation = next
                }
            }
        }
        if (listener.canDetectOrientation()) {
            listener.enable()
        }
        onDispose {
            listener.disable()
        }
    }

    LaunchedEffect(focusPoint) {
        if (focusPoint != null) {
            delay(900L)
            focusPoint = null
        }
    }

    LaunchedEffect(showShutterFlash) {
        if (showShutterFlash) {
            delay(130L)
            showShutterFlash = false
        }
    }

    var thumbnailBitmap by remember { mutableStateOf<Bitmap?>(null) }
    val latestUriString = lastSavedUri?.toString() ?: activeProject?.photos?.firstOrNull()?.uriString
    LaunchedEffect(latestUriString) {
        thumbnailBitmap = latestUriString?.let { uriStr ->
            withContext(Dispatchers.IO) {
                loadThumbnailBitmap(context, Uri.parse(uriStr))
            }
        }
    }

    if (!hasCameraPermission) {
        PermissionRequiredView(
            onBack = onBack,
            onRequest = {
                permissionLauncher.launch(
                    arrayOf(
                        Manifest.permission.CAMERA,
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    )
                )
            }
        )
        return
    }

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    var camera by remember { mutableStateOf<Camera?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var cameraProviderRef by remember { mutableStateOf<ProcessCameraProvider?>(null) }
    var rebindTrigger by remember { mutableIntStateOf(0) }

    val bindCameraUseCases: (ProcessCameraProvider) -> Unit = { cameraProvider ->
        val preview = Preview.Builder().build().also {
            it.surfaceProvider = previewView.surfaceProvider
        }
        val capture = ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY)
            .setFlashMode(flashMode)
            .setTargetRotation(deviceRotation)
            .build()
        val selector = CameraSelector.Builder()
            .requireLensFacing(lensFacing)
            .build()

        try {
            cameraProvider.unbindAll()
            camera = cameraProvider.bindToLifecycle(
                lifecycleOwner,
                selector,
                preview,
                capture
            )
            imageCapture = capture
            zoomRatio = 1f
        } catch (e: Exception) {
            Toast.makeText(
                context,
                "相机启动失败：${e.localizedMessage ?: "请重试"}",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    LaunchedEffect(lensFacing, rebindTrigger) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            val cameraProvider = providerFuture.get()
            cameraProviderRef = cameraProvider
            bindCameraUseCases(cameraProvider)
        }, ContextCompat.getMainExecutor(context))
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val provider = cameraProviderRef
                val capture = imageCapture
                if (provider == null || capture == null || !provider.isBound(capture)) {
                    rebindTrigger++
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(flashMode, imageCapture) {
        imageCapture?.flashMode = flashMode
    }

    LaunchedEffect(deviceRotation, imageCapture) {
        imageCapture?.targetRotation = deviceRotation
    }

    val capturePhoto: () -> Unit = {
        val capture = imageCapture
        val provider = cameraProviderRef
        if (capture == null || provider == null || !provider.isBound(capture)) {
            rebindTrigger++
            Toast.makeText(context, "正在重新连接相机，请再按一次快门", Toast.LENGTH_SHORT).show()
        } else if (!isCapturing) {
            showShutterFlash = true
            val tempFile = File(context.cacheDir, "raw_${System.currentTimeMillis()}.jpg")
            val outputOptions = ImageCapture.OutputFileOptions.Builder(tempFile).build()
            capture.takePicture(
                outputOptions,
                ContextCompat.getMainExecutor(context),
                object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                        viewModel.processCapturedPhoto(tempFile)
                    }

                    override fun onError(exception: ImageCaptureException) {
                        tempFile.delete()
                        if (exception.message?.contains("Not bound", ignoreCase = true) == true) {
                            rebindTrigger++
                            Toast.makeText(context, "相机刚恢复连接，请再拍一次", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(
                                context,
                                "拍照失败：${exception.localizedMessage ?: "请重试"}",
                                Toast.LENGTH_SHORT
                            ).show()
                        }
                    }
                }
            )
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            TopControlBar(
                flashMode = flashMode,
                addressText = config.effectiveAddress(locationState),
                isLocked = config.manualAddressLocked,
                isLocating = locationState.isLoading,
                isLandscape = deviceRotation == Surface.ROTATION_90 || deviceRotation == Surface.ROTATION_270,
                project = activeProject,
                sheet = activeSheet,
                activeSpecialType = activeSpecialType,
                onBack = onBack,
                onToggleFlash = {
                    flashMode = when (flashMode) {
                        ImageCapture.FLASH_MODE_AUTO -> ImageCapture.FLASH_MODE_ON
                        ImageCapture.FLASH_MODE_ON -> ImageCapture.FLASH_MODE_OFF
                        else -> ImageCapture.FLASH_MODE_AUTO
                    }
                },
                onAddressClick = { showQuickEdit = true },
                onRefreshLocation = { viewModel.refreshLocation(forceRegeo = true) },
                onOpenSettings = { showSettings = true }
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            focusPoint = offset
                            val meteringPoint = previewView.meteringPointFactory.createPoint(
                                offset.x,
                                offset.y
                            )
                            val action = FocusMeteringAction.Builder(meteringPoint)
                                .setAutoCancelDuration(3, TimeUnit.SECONDS)
                                .build()
                            camera?.cameraControl?.startFocusAndMetering(action)
                        }
                    }
                    .pointerInput(Unit) {
                        detectTransformGestures { _, _, zoomChange, _ ->
                            val cam = camera ?: return@detectTransformGestures
                            val zoomState = cam.cameraInfo.zoomState.value ?: return@detectTransformGestures
                            val nextZoom = (zoomRatio * zoomChange).coerceIn(
                                zoomState.minZoomRatio,
                                zoomState.maxZoomRatio
                            )
                            zoomRatio = nextZoom
                            cam.cameraControl.setZoomRatio(nextZoom)
                        }
                    }
            ) {
                AndroidView(
                    factory = { previewView },
                    modifier = Modifier.fillMaxSize()
                )

                if (zoomRatio > 1.05f) {
                    Surface(
                        color = Color.Black.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 12.dp)
                    ) {
                        Text(
                            text = String.format(Locale.US, "%.1fx", zoomRatio),
                            color = Color.White,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }

                val density = LocalDensity.current
                focusPoint?.let { pt ->
                    val ringRadiusPx = with(density) { 28.dp.toPx() }
                    Box(
                        modifier = Modifier
                            .offset {
                                IntOffset(
                                    (pt.x - ringRadiusPx).roundToInt(),
                                    (pt.y - ringRadiusPx).roundToInt()
                                )
                            }
                            .size(56.dp)
                            .border(2.dp, Color(0xFFFFD600), CircleShape)
                    )
                }

                val watermarkUiRotation = surfaceRotationToUiDegrees(deviceRotation)
                val watermarkAlignment = resolveRotatedWatermarkAlignment(
                    position = config.position,
                    deviceRotation = deviceRotation
                )
                WatermarkOverlay(
                    config = config,
                    locationState = locationState,
                    currentTimeMillis = currentTimeMillis,
                    activeProject = activeProject,
                    activeSheet = if (activeSpecialType == null) activeSheet else null,
                    activeItem = if (activeSpecialType == null) activeItem else null,
                    multiShotIndex = if (activeSpecialType == null) previewShotIndex else null,
                    multiShotTarget = if (activeSpecialType == null) previewShotTarget else null,
                    specialType = activeSpecialType,
                    specialLabel = specialPhotoLabel,
                    specialQuantity = specialSurplusQuantity,
                    onClick = { showQuickRemark = true },
                    modifier = Modifier
                        .align(watermarkAlignment)
                        .padding(14.dp)
                        .rotateWithLayout(watermarkUiRotation)
                )

                androidx.compose.animation.AnimatedVisibility(
                    visible = showShutterFlash,
                    enter = fadeIn(),
                    exit = fadeOut(),
                    modifier = Modifier.fillMaxSize()
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color.White.copy(alpha = 0.65f))
                    )
                }
            }

            // 当前已填写备注时显示极简 1 行提示条（点文字秒改，点 × 立即清空；空备注时不占空间）
            if (config.remark.isNotBlank()) {
                ActiveRemarkBanner(
                    remark = config.remark,
                    clearAfterItem = config.clearRemarkAfterItem,
                    onEdit = { showQuickRemark = true },
                    onClear = { viewModel.updateRemark("") }
                )
            }

            val currentSpecial = activeSpecialType
            if (currentSpecial != null) {
                // 专项拍照模式：顶部模式栏 + 一键返回盘点表，底部专项类型快捷切换条（不显示无关的在库/盘亏状态）
                SpecialModeBar(
                    specialType = currentSpecial,
                    label = specialPhotoLabel,
                    quantity = specialSurplusQuantity,
                    hasSheet = activeSheet != null,
                    onOpenPicker = { showInventoryPicker = true },
                    onEditInfo = {
                        specialDialogRequest = SpecialDialogRequest(
                            type = currentSpecial,
                            initialLabel = specialPhotoLabel,
                            initialQty = specialSurplusQuantity,
                            titleOverride = if (currentSpecial == SpecialPhotoType.SURPLUS_ITEM) {
                                "修改当前盘盈物品信息"
                            } else {
                                "修改专项照片主题"
                            }
                        )
                    },
                    onExitSpecialMode = { viewModel.exitSpecialPhotoMode() }
                )

                SpecialModeQuickBar(
                    activeType = currentSpecial,
                    onSelectType = { type ->
                        when (type) {
                            SpecialPhotoType.SURPLUS_ITEM -> {
                                specialDialogRequest = SpecialDialogRequest(
                                    type = type,
                                    initialLabel = "",
                                    initialQty = "1",
                                    titleOverride = if (currentSpecial == SpecialPhotoType.SURPLUS_ITEM) {
                                        "登记下一件表外盘盈"
                                    } else {
                                        "登记表外盘盈物品"
                                    }
                                )
                            }
                            SpecialPhotoType.OTHER -> {
                                specialDialogRequest = SpecialDialogRequest(
                                    type = type,
                                    initialLabel = if (currentSpecial == SpecialPhotoType.OTHER) specialPhotoLabel else "",
                                    initialQty = "1"
                                )
                            }
                            else -> viewModel.enterSpecialPhotoMode(type)
                        }
                    }
                )
            } else {
                // 第一排：物品下拉选择框
                ItemDropdownBar(
                    project = activeProject,
                    sheet = activeSheet,
                    activeItem = activeItem,
                    freeItemName = config.freeItemName,
                    targetQty = targetQty,
                    takenCount = takenCount,
                    isMultiShotActive = isMultiShotActive,
                    onOpenDropdown = { showInventoryPicker = true },
                    onPrevItem = { viewModel.selectRelativeItem(-1) },
                    onNextItem = { viewModel.selectRelativeItem(1) }
                )

                // 第二排：左侧「盘点状态」独立下拉框 ｜ 右侧统一的「单拍｜连拍/多拍」两段式开关
                StatusAndShotControlBar(
                    selectedStatus = config.currentStatus,
                    targetQty = targetQty,
                    takenCount = takenCount,
                    isMultiShotActive = isMultiShotActive,
                    hasActiveItem = activeItem != null,
                    canQuickMarkNoPhoto = activeItem != null && config.currentStatus == InventoryStatus.MISSING,
                    onSelectStatus = { viewModel.setCurrentStatus(it) },
                    onQuickMarkNoPhoto = { viewModel.markCurrentItemWithoutPhoto() },
                    onSelectMultiShot = { viewModel.setMultiShotMode(it) },
                    onFinishAndAdvance = { viewModel.finishCurrentItemAndAdvance() }
                )
            }

            BottomShutterBar(
                thumbnailBitmap = thumbnailBitmap,
                isCapturing = isCapturing,
                onOpenGallery = {
                    val uriStr = latestUriString
                    if (uriStr != null) {
                        val intent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(Uri.parse(uriStr), "image/*")
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        try {
                            context.startActivity(intent)
                        } catch (_: Exception) {
                            Toast.makeText(context, "请在系统相册「盘点水印相机」中查看", Toast.LENGTH_SHORT).show()
                        }
                    } else {
                        Toast.makeText(context, "拍照后可在此预览最新水印照", Toast.LENGTH_SHORT).show()
                    }
                },
                onCapture = capturePhoto,
                onOpenQuickRemark = { showQuickRemark = true },
                hasRemark = config.remark.isNotBlank(),
                onSwitchCamera = {
                    lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                        CameraSelector.LENS_FACING_FRONT
                    } else {
                        CameraSelector.LENS_FACING_BACK
                    }
                }
            )
        }

        if (isParsingFile) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.6f)),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                        Text("正在解析盘点表…")
                    }
                }
            }
        }
    }

    if (showInventoryPicker) {
        InventoryPickerSheet(
            project = activeProject,
            sheet = activeSheet,
            selectedItemId = activeItem?.id,
            freeItemName = config.freeItemName,
            activeSpecialType = activeSpecialType,
            onSelectSheet = { viewModel.selectSheet(it) },
            onSelectItem = { viewModel.selectInventoryItem(it) },
            onSelectFreeItem = { name ->
                viewModel.selectInventoryItem(null)
                viewModel.updateFreeItemName(name)
            },
            onSelectSpecialMode = { type ->
                if (type == SpecialPhotoType.SURPLUS_ITEM || type == SpecialPhotoType.OTHER) {
                    specialDialogRequest = SpecialDialogRequest(type = type)
                } else {
                    viewModel.enterSpecialPhotoMode(type)
                }
            },
            onImportClick = launchImportInCamera?.let { launcher ->
                {
                    showInventoryPicker = false
                    launcher()
                }
            },
            onResetItem = { itemId ->
                val p = activeProject
                val s = activeSheet
                if (p != null && s != null) viewModel.resetItemCounted(p.id, s.id, itemId)
            },
            onDismiss = { showInventoryPicker = false }
        )
    }

    specialDialogRequest?.let { req ->
        SpecialPhotoInputDialog(
            type = req.type,
            initialLabel = req.initialLabel,
            initialQuantity = req.initialQty,
            confirmText = "确认切换",
            titleOverride = req.titleOverride,
            onConfirm = { label, qty ->
                specialDialogRequest = null
                viewModel.enterSpecialPhotoMode(
                    specialType = req.type,
                    label = label,
                    surplusQuantity = qty
                )
            },
            onDismiss = { specialDialogRequest = null }
        )
    }

    if (showQuickRemark) {
        QuickRemarkSheet(
            config = config,
            viewModel = viewModel,
            onDismiss = { showQuickRemark = false }
        )
    }

    if (showQuickEdit) {
        QuickEditSheet(
            config = config,
            locationState = locationState,
            activeSheet = activeSheet,
            activeItem = activeItem,
            viewModel = viewModel,
            onDismiss = { showQuickEdit = false }
        )
    }

    if (showSettings) {
        SettingsSheet(
            config = config,
            locationState = locationState,
            viewModel = viewModel,
            activeProject = activeProject,
            activeSheet = activeSheet,
            activeItem = activeItem,
            onDismiss = { showSettings = false }
        )
    }
}

@Composable
private fun TopControlBar(
    flashMode: Int,
    addressText: String,
    isLocked: Boolean,
    isLocating: Boolean,
    isLandscape: Boolean,
    project: InventoryProject?,
    sheet: InventorySheet?,
    activeSpecialType: SpecialPhotoType?,
    onBack: () -> Unit,
    onToggleFlash: () -> Unit,
    onAddressClick: () -> Unit,
    onRefreshLocation: () -> Unit,
    onOpenSettings: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 6.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(36.dp)) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = "返回项目",
                tint = Color.White,
                modifier = Modifier.size(22.dp)
            )
        }

        IconButton(onClick = onToggleFlash, modifier = Modifier.size(36.dp)) {
            val icon = when (flashMode) {
                ImageCapture.FLASH_MODE_ON -> Icons.Rounded.FlashOn
                ImageCapture.FLASH_MODE_OFF -> Icons.Rounded.FlashOff
                else -> Icons.Rounded.FlashAuto
            }
            Icon(icon, contentDescription = "闪光灯", tint = Color.White, modifier = Modifier.size(20.dp))
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF1A1F29))
                .clickable(onClick = onAddressClick)
                .padding(horizontal = 9.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (isLocked) Icons.Rounded.Lock else Icons.Rounded.LocationOn,
                contentDescription = null,
                tint = if (isLocked) Color(0xFFFF9A2E) else Color(0xFF4080FF),
                modifier = Modifier.size(14.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = addressText,
                color = Color.White,
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            if (isLocating) {
                CircularProgressIndicator(
                    modifier = Modifier.size(13.dp),
                    strokeWidth = 2.dp,
                    color = Color.White
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "刷新定位",
                    tint = Color.White.copy(alpha = 0.75f),
                    modifier = Modifier
                        .size(16.dp)
                        .clickable(onClick = onRefreshLocation)
                )
            }
        }

        if (isLandscape) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF1E3A2F)
            ) {
                Text(
                    text = "横拍",
                    color = Color(0xFF7FE69A),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                )
            }
        } else if (activeSpecialType != null) {
            val isSurplus = activeSpecialType == SpecialPhotoType.SURPLUS_ITEM
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (isSurplus) Color(0xFF361F54) else Color(0xFF12364A)
            ) {
                Text(
                    text = activeSpecialType.label,
                    color = if (isSurplus) Color(0xFFD5B6FF) else Color(0xFF7DD3FC),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                )
            }
        } else if (project != null && sheet != null) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFF1A2D4D),
                modifier = Modifier.clickable(onClick = onBack)
            ) {
                Text(
                    text = "${sheet.countedCount}/${sheet.totalCount}",
                    color = Color(0xFF7EB0FF),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                )
            }
        }

        IconButton(onClick = onOpenSettings, modifier = Modifier.size(36.dp)) {
            Icon(Icons.Rounded.Settings, contentDescription = "水印设置", tint = Color.White, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun ItemDropdownBar(
    project: InventoryProject?,
    sheet: InventorySheet?,
    activeItem: InventoryItem?,
    freeItemName: String,
    targetQty: Int,
    takenCount: Int,
    isMultiShotActive: Boolean,
    onOpenDropdown: () -> Unit,
    onPrevItem: () -> Unit,
    onNextItem: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        if (sheet != null) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF1A202B))
                    .clickable(onClick = onPrevItem),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.ChevronLeft, contentDescription = "上一项", tint = Color.White)
            }
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF1A2230))
                .border(
                    width = 1.dp,
                    color = when {
                        activeItem?.counted == true -> Color(0xFF00B42A).copy(alpha = 0.65f)
                        isMultiShotActive -> Color(0xFFFF7D00).copy(alpha = 0.75f)
                        else -> Color(0xFF4080FF).copy(alpha = 0.55f)
                    },
                    shape = RoundedCornerShape(12.dp)
                )
                .clickable(onClick = onOpenDropdown)
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (activeItem?.counted == true) Icons.Rounded.CheckCircle else Icons.Rounded.Inventory2,
                contentDescription = null,
                tint = when {
                    activeItem?.counted == true -> Color(0xFF00B42A)
                    isMultiShotActive -> Color(0xFFFF9A2E)
                    else -> Color(0xFF7EB0FF)
                },
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                val primaryText = when {
                    sheet != null && activeItem != null -> activeItem.displayLabel(sheet)
                    freeItemName.isNotBlank() -> "物品：$freeItemName"
                    sheet != null -> "点击下拉选择当前盘点物品"
                    project != null -> "点击导入盘点表或输入物品名"
                    else -> "随手拍模式（点击可填物品名称）"
                }
                Text(
                    text = primaryText,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (sheet != null && activeItem != null) {
                    val sub = buildString {
                        if (project != null && project.sheets.size > 1) append("${sheet.name} · ")
                        when {
                            isMultiShotActive && targetQty > 1 && takenCount == 0 ->
                                append("数量 $targetQty · 默认连拍（拍几张自定，可切单拍）")
                            isMultiShotActive && targetQty > 1 ->
                                append("数量 $targetQty · 连拍已拍 $takenCount 张（拍完点下一项）")
                            isMultiShotActive ->
                                append("连拍模式 · 已拍 $takenCount 张")
                            !isMultiShotActive && targetQty > 1 && !activeItem.counted ->
                                append("数量 $targetQty · 已切单拍，拍 1 张即过账")
                            activeItem.counted ->
                                append("✓ 已盘（${activeItem.status?.label ?: ""} · ${takenCount}张）")
                            else -> append("待盘 · 拍照即过账")
                        }
                    }
                    Text(
                        text = sub,
                        color = when {
                            isMultiShotActive && (!activeItem.counted || targetQty <= 1) -> Color(0xFFFFB259)
                            activeItem.counted -> Color(0xFF7FE69A)
                            else -> Color(0xFF9EA8B8)
                        },
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else if (isMultiShotActive) {
                    Text(
                        text = "多拍模式已开启 · 已拍 $takenCount 张",
                        color = Color(0xFFFFB259),
                        fontSize = 11.sp
                    )
                }
            }
            Icon(
                imageVector = Icons.Rounded.ArrowDropDown,
                contentDescription = "展开物品下拉框",
                tint = Color.White.copy(alpha = 0.85f)
            )
        }

        if (sheet != null) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF1A202B))
                    .clickable(onClick = onNextItem),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Rounded.ChevronRight, contentDescription = "下一项", tint = Color.White)
            }
        }
    }
}

@Composable
private fun StatusAndShotControlBar(
    selectedStatus: InventoryStatus,
    targetQty: Int,
    takenCount: Int,
    isMultiShotActive: Boolean,
    hasActiveItem: Boolean,
    canQuickMarkNoPhoto: Boolean,
    onSelectStatus: (InventoryStatus) -> Unit,
    onQuickMarkNoPhoto: () -> Unit,
    onSelectMultiShot: (Boolean) -> Unit,
    onFinishAndAdvance: () -> Unit
) {
    val statusColor = Color(selectedStatus.colorArgb)
    var statusMenuExpanded by remember { mutableStateOf(false) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        // 左侧区域：独立的「盘点状态」下拉框（与多拍彻底区分）
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Box {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF1A1F29))
                        .border(1.dp, statusColor.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                        .clickable { statusMenuExpanded = true }
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(statusColor)
                    )
                    Text(
                        text = selectedStatus.label,
                        color = Color.White,
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Icon(
                        imageVector = Icons.Rounded.ArrowDropDown,
                        contentDescription = "选择盘点状态",
                        tint = Color.White.copy(alpha = 0.8f),
                        modifier = Modifier.size(18.dp)
                    )
                }

                DropdownMenu(
                    expanded = statusMenuExpanded,
                    onDismissRequest = { statusMenuExpanded = false }
                ) {
                    InventoryStatus.entries.forEach { status ->
                        val dotColor = Color(status.colorArgb)
                        val isSelected = status == selectedStatus
                        DropdownMenuItem(
                            text = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(9.dp)
                                            .clip(CircleShape)
                                            .background(dotColor)
                                    )
                                    Text(
                                        text = status.label,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal
                                    )
                                }
                            },
                            trailingIcon = if (isSelected) {
                                {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = null,
                                        tint = dotColor,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            } else {
                                null
                            },
                            onClick = {
                                statusMenuExpanded = false
                                onSelectStatus(status)
                            }
                        )
                    }
                }
            }

            if (canQuickMarkNoPhoto) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF4A1D24),
                    modifier = Modifier
                        .border(1.dp, Color(0xFFF53F3F), RoundedCornerShape(10.dp))
                        .clickable(onClick = onQuickMarkNoPhoto)
                ) {
                    Text(
                        text = "免拍记盘亏",
                        color = Color(0xFFFFB4B4),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp)
                    )
                }
            }
        }

        // 右侧区域：统一的两段式「单拍 | 连拍/多拍」开关（数量 > 1 自动默认落在连拍，可随时点切回单拍）
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF1A1F29))
                    .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(10.dp))
                    .padding(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (!isMultiShotActive) Color(0xFF2F384A) else Color.Transparent)
                        .clickable { if (isMultiShotActive) onSelectMultiShot(false) }
                        .padding(horizontal = 9.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "单拍",
                        color = if (!isMultiShotActive) Color.White else Color.White.copy(alpha = 0.55f),
                        fontSize = 11.5.sp,
                        fontWeight = if (!isMultiShotActive) FontWeight.Bold else FontWeight.Normal
                    )
                }
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (isMultiShotActive) Color(0xFFFF7D00) else Color.Transparent)
                        .clickable { if (!isMultiShotActive) onSelectMultiShot(true) }
                        .padding(horizontal = 9.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BurstMode,
                        contentDescription = if (targetQty > 1) "连拍" else "多拍",
                        tint = if (isMultiShotActive) Color.White else Color(0xFFFFB259),
                        modifier = Modifier.size(13.dp)
                    )
                    val multiLabel = if (isMultiShotActive && takenCount > 0) {
                        "连拍($takenCount)"
                    } else {
                        "连拍"
                    }
                    Text(
                        text = multiLabel,
                        color = if (isMultiShotActive) Color.White else Color.White.copy(alpha = 0.7f),
                        fontSize = 11.5.sp,
                        fontWeight = if (isMultiShotActive) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }

            if (isMultiShotActive && takenCount > 0) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF123B24),
                    modifier = Modifier
                        .border(1.dp, Color(0xFF00B42A), RoundedCornerShape(10.dp))
                        .clickable(onClick = onFinishAndAdvance)
                ) {
                    Text(
                        text = if (hasActiveItem) "下一项 →" else "完成 →",
                        color = Color(0xFF7FE69A),
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SpecialModeBar(
    specialType: SpecialPhotoType,
    label: String,
    quantity: String,
    hasSheet: Boolean,
    onOpenPicker: () -> Unit,
    onEditInfo: () -> Unit,
    onExitSpecialMode: () -> Unit
) {
    val isSurplus = specialType == SpecialPhotoType.SURPLUS_ITEM
    val accentColor = if (isSurplus) Color(InventoryStatus.SURPLUS.colorArgb) else Color(0xFF0EA5E9)
    val canEditInfo = isSurplus || specialType == SpecialPhotoType.OTHER

    val primaryText = when {
        isSurplus -> {
            val itemName = label.ifBlank { "未命名盘盈物品" }
            val qtySuffix = quantity.trim().takeIf { it.isNotEmpty() }?.let { "（×$it）" }.orEmpty()
            "表外盘盈 · $itemName$qtySuffix"
        }
        label.isNotBlank() && label != specialType.label -> "${specialType.label} · $label"
        else -> "专项拍摄：${specialType.label}"
    }
    val subText = if (isSurplus) {
        "拍照后自动记入表外盘盈清单 · 点右侧可改名或切回盘点表"
    } else {
        "照片自动归档到「${specialType.folderName}」· 不混入盘点表条目"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF1A2230))
                .border(1.dp, accentColor.copy(alpha = 0.75f), RoundedCornerShape(12.dp))
                .clickable(onClick = onOpenPicker)
                .padding(horizontal = 11.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.PhotoCamera,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = primaryText,
                    color = Color.White,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subText,
                    color = accentColor.copy(alpha = 0.9f),
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (canEditInfo) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(accentColor.copy(alpha = 0.2f))
                        .clickable(onClick = onEditInfo),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Edit,
                        contentDescription = "编辑名称",
                        tint = Color.White,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(11.dp),
            color = Color(0xFF1D2C44),
            modifier = Modifier
                .border(1.dp, Color(0xFF4080FF).copy(alpha = 0.75f), RoundedCornerShape(11.dp))
                .clickable(onClick = onExitSpecialMode)
        ) {
            Text(
                text = if (hasSheet) "返回盘点表 →" else "退出专项",
                color = Color(0xFF8CC0FF),
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
            )
        }
    }
}

@Composable
private fun SpecialModeQuickBar(
    activeType: SpecialPhotoType,
    onSelectType: (SpecialPhotoType) -> Unit
) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        contentPadding = PaddingValues(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        items(SpecialPhotoType.entries) { type ->
            val isSelected = type == activeType
            val isSurplus = type == SpecialPhotoType.SURPLUS_ITEM
            val accentColor = if (isSurplus) Color(InventoryStatus.SURPLUS.colorArgb) else Color(0xFF0EA5E9)
            val labelText = when {
                isSurplus && isSelected -> "+ 下一件盘盈"
                isSurplus -> "+ 表外盘盈"
                else -> type.label
            }
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (isSelected) accentColor else Color(0xFF1A1F29),
                modifier = Modifier
                    .border(
                        width = 1.dp,
                        color = if (isSelected) accentColor else accentColor.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(10.dp)
                    )
                    .clickable { onSelectType(type) }
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    if (isSurplus && isSelected) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(13.dp)
                        )
                    }
                    Text(
                        text = if (isSurplus && isSelected) "下一件盘盈" else labelText,
                        color = if (isSelected) Color.White else Color.White.copy(alpha = 0.85f),
                        fontSize = 11.5.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }
    }
}

@Composable
private fun ActiveRemarkBanner(
    remark: String,
    clearAfterItem: Boolean,
    onEdit: () -> Unit,
    onClear: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(top = 6.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Color(0xFF1E293B))
            .border(1.dp, Color(0xFF4080FF).copy(alpha = 0.45f), RoundedCornerShape(10.dp))
            .clickable(onClick = onEdit)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.EditNote,
            contentDescription = null,
            tint = Color(0xFF7EB0FF),
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = "备注：$remark",
            color = Color.White,
            fontSize = 12.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (clearAfterItem) {
            Text(
                text = "单次",
                color = Color(0xFF9EA8B8),
                fontSize = 10.5.sp
            )
        }
        Icon(
            imageVector = Icons.Rounded.Close,
            contentDescription = "一键清空备注",
            tint = Color.White.copy(alpha = 0.75f),
            modifier = Modifier
                .size(18.dp)
                .clickable(onClick = onClear)
        )
    }
}

@Composable
private fun BottomShutterBar(
    thumbnailBitmap: Bitmap?,
    isCapturing: Boolean,
    onOpenGallery: () -> Unit,
    onCapture: () -> Unit,
    onOpenQuickRemark: () -> Unit,
    hasRemark: Boolean,
    onSwitchCamera: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(50.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF1C2128))
                .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(10.dp))
                .clickable(onClick = onOpenGallery),
            contentAlignment = Alignment.Center
        ) {
            if (thumbnailBitmap != null) {
                Image(
                    bitmap = thumbnailBitmap.asImageBitmap(),
                    contentDescription = "查看最近水印照",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.PhotoLibrary,
                    contentDescription = "相册",
                    tint = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.size(24.dp)
                )
            }
        }

        Box(
            modifier = Modifier
                .size(74.dp)
                .clip(CircleShape)
                .border(4.dp, Color.White, CircleShape)
                .padding(6.dp)
                .clip(CircleShape)
                .background(if (isCapturing) Color.Gray else Color.White)
                .clickable(enabled = !isCapturing, onClick = onCapture),
            contentAlignment = Alignment.Center
        ) {
            if (isCapturing) {
                CircularProgressIndicator(
                    modifier = Modifier.size(26.dp),
                    strokeWidth = 3.dp,
                    color = Color.Black
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onOpenQuickRemark,
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(if (hasRemark) Color(0xFF165DFF) else Color(0xFF1E2430))
            ) {
                Icon(
                    imageVector = Icons.Rounded.EditNote,
                    contentDescription = "快速备注",
                    tint = Color.White
                )
            }
            IconButton(
                onClick = onSwitchCamera,
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF1E2430))
            ) {
                Icon(
                    imageVector = Icons.Rounded.Cameraswitch,
                    contentDescription = "切换前后镜头",
                    tint = Color.White
                )
            }
        }
    }
}

@Composable
private fun PermissionRequiredView(
    onBack: () -> Unit,
    onRequest: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF0E1117))
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "需要相机与定位权限",
            style = MaterialTheme.typography.titleLarge,
            color = Color.White,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = "盘点水印相机需要调用摄像头拍照，并使用位置权限读取当前拍摄地址。所有照片和盘点记录均保存在本地。",
            style = MaterialTheme.typography.bodyMedium,
            color = Color(0xFFB1BAC4)
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onRequest) {
            Text("授予权限并开始盘点")
        }
        Spacer(Modifier.height(8.dp))
        androidx.compose.material3.TextButton(onClick = onBack) {
            Text("先返回项目页")
        }
    }
}

private fun mapSensorAngleToSurfaceRotation(angle: Int, currentRotation: Int): Int {
    return when {
        angle >= 330 || angle <= 30 -> Surface.ROTATION_0
        angle in 60..120 -> Surface.ROTATION_270 // 顺时针横握（顶部朝右）
        angle in 150..210 -> Surface.ROTATION_180
        angle in 240..300 -> Surface.ROTATION_90 // 逆时针横握（顶部朝左，最常用横拍）
        else -> currentRotation // 迟滞区间保持当前方向，防轻微晃动抖动
    }
}

private fun surfaceRotationToUiDegrees(deviceRotation: Int): Int {
    return when (deviceRotation) {
        Surface.ROTATION_90 -> 90
        Surface.ROTATION_270 -> -90
        Surface.ROTATION_180 -> 180
        else -> 0
    }
}

private fun resolveRotatedWatermarkAlignment(
    position: WatermarkPosition,
    deviceRotation: Int
): Alignment {
    return when (deviceRotation) {
        Surface.ROTATION_90 -> when (position) {
            WatermarkPosition.BOTTOM_LEFT -> Alignment.TopStart
            WatermarkPosition.BOTTOM_RIGHT -> Alignment.BottomStart
            WatermarkPosition.TOP_LEFT -> Alignment.TopEnd
            WatermarkPosition.TOP_RIGHT -> Alignment.BottomEnd
        }
        Surface.ROTATION_270 -> when (position) {
            WatermarkPosition.BOTTOM_LEFT -> Alignment.BottomEnd
            WatermarkPosition.BOTTOM_RIGHT -> Alignment.TopEnd
            WatermarkPosition.TOP_LEFT -> Alignment.BottomStart
            WatermarkPosition.TOP_RIGHT -> Alignment.TopStart
        }
        Surface.ROTATION_180 -> when (position) {
            WatermarkPosition.BOTTOM_LEFT -> Alignment.TopEnd
            WatermarkPosition.BOTTOM_RIGHT -> Alignment.TopStart
            WatermarkPosition.TOP_LEFT -> Alignment.BottomEnd
            WatermarkPosition.TOP_RIGHT -> Alignment.BottomStart
        }
        else -> when (position) {
            WatermarkPosition.BOTTOM_LEFT -> Alignment.BottomStart
            WatermarkPosition.BOTTOM_RIGHT -> Alignment.BottomEnd
            WatermarkPosition.TOP_LEFT -> Alignment.TopStart
            WatermarkPosition.TOP_RIGHT -> Alignment.TopEnd
        }
    }
}

/**
 * 旋转 Composable 并同步交换宽高布局边界，确保横拍 90°/-90° 时水印严丝合缝贴合画幅角落且不被裁切。
 */
private fun Modifier.rotateWithLayout(degrees: Int): Modifier = this.layout { measurable, constraints ->
    val isQuarterTurn = degrees == 90 || degrees == -90
    val childConstraints = if (isQuarterTurn) {
        Constraints(
            minWidth = constraints.minHeight,
            maxWidth = constraints.maxHeight,
            minHeight = constraints.minWidth,
            maxHeight = constraints.maxWidth
        )
    } else {
        constraints
    }
    val placeable = measurable.measure(childConstraints)
    if (isQuarterTurn) {
        layout(placeable.height, placeable.width) {
            placeable.placeWithLayer(
                x = (placeable.height - placeable.width) / 2,
                y = (placeable.width - placeable.height) / 2
            ) {
                rotationZ = degrees.toFloat()
            }
        }
    } else if (degrees == 180) {
        layout(placeable.width, placeable.height) {
            placeable.placeWithLayer(0, 0) {
                rotationZ = 180f
            }
        }
    } else {
        layout(placeable.width, placeable.height) {
            placeable.placeRelative(0, 0)
        }
    }
}

private fun loadThumbnailBitmap(context: android.content.Context, uri: Uri): Bitmap? {
    return try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val maxSide = maxOf(info.size.width, info.size.height)
                val sample = (maxSide / 200).coerceAtLeast(1)
                decoder.setTargetSampleSize(sample)
            }
        } else {
            @Suppress("DEPRECATION")
            MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
        }
    } catch (_: Exception) {
        null
    }
}
