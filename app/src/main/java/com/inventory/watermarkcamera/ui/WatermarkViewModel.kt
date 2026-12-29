package com.inventory.watermarkcamera.ui

import android.app.Application
import android.location.Location
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.inventory.watermarkcamera.data.InventoryFileParser
import com.inventory.watermarkcamera.data.InventoryRepository
import com.inventory.watermarkcamera.data.WatermarkPreferences
import com.inventory.watermarkcamera.data.ZipExportResult
import com.inventory.watermarkcamera.location.AmapRegeoClient
import com.inventory.watermarkcamera.location.CoordTransform
import com.inventory.watermarkcamera.location.LocationTracker
import com.inventory.watermarkcamera.model.AccentColorOption
import com.inventory.watermarkcamera.model.InventoryItem
import com.inventory.watermarkcamera.model.InventoryProject
import com.inventory.watermarkcamera.model.InventorySheet
import com.inventory.watermarkcamera.model.InventoryStatus
import com.inventory.watermarkcamera.model.LocationState
import com.inventory.watermarkcamera.model.ParsedFileBundle
import com.inventory.watermarkcamera.model.ParsedTableSection
import com.inventory.watermarkcamera.model.ProjectPhotoRecord
import com.inventory.watermarkcamera.model.SectionImportPlan
import com.inventory.watermarkcamera.model.SpecialPhotoType
import com.inventory.watermarkcamera.model.SurplusRecord
import com.inventory.watermarkcamera.model.TimeFormatOption
import com.inventory.watermarkcamera.model.WatermarkConfig
import com.inventory.watermarkcamera.model.WatermarkPosition
import com.inventory.watermarkcamera.model.WatermarkStyle
import com.inventory.watermarkcamera.watermark.WatermarkRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

sealed interface AppDestination {
    data object ProjectList : AppDestination
    data class ProjectDetail(val projectId: String) : AppDestination
    data class Camera(val projectId: String?) : AppDestination
}

class WatermarkViewModel(application: Application) : AndroidViewModel(application) {

    private val preferences = WatermarkPreferences(application)
    private val inventoryRepository = InventoryRepository(application)
    private val locationTracker = LocationTracker(application)
    private val amapRegeoClient = AmapRegeoClient(application)

    private val _destination = MutableStateFlow<AppDestination>(AppDestination.ProjectList)
    val destination: StateFlow<AppDestination> = _destination.asStateFlow()

    private val _config = MutableStateFlow(preferences.load())
    val config: StateFlow<WatermarkConfig> = _config.asStateFlow()

    private val _projects = MutableStateFlow(inventoryRepository.loadProjects())
    val projects: StateFlow<List<InventoryProject>> = _projects.asStateFlow()

    private val _activeProjectId = MutableStateFlow<String?>(null)
    val activeProjectId: StateFlow<String?> = _activeProjectId.asStateFlow()

    private val _activeSheetId = MutableStateFlow<String?>(null)
    val activeSheetId: StateFlow<String?> = _activeSheetId.asStateFlow()

    private val _activeItemId = MutableStateFlow<String?>(null)
    val activeItemId: StateFlow<String?> = _activeItemId.asStateFlow()

    val activeProject: StateFlow<InventoryProject?> = combine(_projects, _activeProjectId) { list, id ->
        id?.let { pid -> list.find { it.id == pid } }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val activeSheet: StateFlow<InventorySheet?> = combine(activeProject, _activeSheetId) { proj, sid ->
        if (proj == null) return@combine null
        sid?.let { id -> proj.sheets.find { it.id == id } } ?: proj.sheets.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val activeItem: StateFlow<InventoryItem?> = combine(activeSheet, _activeItemId) { sheet, iid ->
        if (sheet == null) return@combine null
        iid?.let { id -> sheet.items.find { it.id == id } }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _pendingImport = MutableStateFlow<Pair<String, ParsedFileBundle>?>(null)
    val pendingImport: StateFlow<Pair<String, ParsedFileBundle>?> = _pendingImport.asStateFlow()

    private val _isParsingFile = MutableStateFlow(false)
    val isParsingFile: StateFlow<Boolean> = _isParsingFile.asStateFlow()

    private val _exportProgressText = MutableStateFlow<String?>(null)
    val exportProgressText: StateFlow<String?> = _exportProgressText.asStateFlow()

    private val _locationState = MutableStateFlow(LocationState())
    val locationState: StateFlow<LocationState> = _locationState.asStateFlow()

    private val _currentTimeMillis = MutableStateFlow(System.currentTimeMillis())
    val currentTimeMillis: StateFlow<Long> = _currentTimeMillis.asStateFlow()

    private val _isCapturing = MutableStateFlow(false)
    val isCapturing: StateFlow<Boolean> = _isCapturing.asStateFlow()

    private val _lastSavedUri = MutableStateFlow<Uri?>(null)
    val lastSavedUri: StateFlow<Uri?> = _lastSavedUri.asStateFlow()

    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    // 拍摄模式手动覆盖：null=按数量智能默认（数量>1 默认连拍，数量=1 默认单拍）；true=手动多拍；false=手动切单拍
    private val _multiShotOverride = MutableStateFlow<Boolean?>(null)
    val multiShotOverride: StateFlow<Boolean?> = _multiShotOverride.asStateFlow()

    // 自由拍照/表外模式下开启多拍时的当前已拍张数
    private val _freeMultiShotCount = MutableStateFlow(0)
    val freeMultiShotCount: StateFlow<Int> = _freeMultiShotCount.asStateFlow()

    // 专项拍照模式（表外盘盈、盘点合影、环境全景、签字单据、其他照片）；null 表示正常按盘点表拍摄
    private val _activeSpecialType = MutableStateFlow<SpecialPhotoType?>(null)
    val activeSpecialType: StateFlow<SpecialPhotoType?> = _activeSpecialType.asStateFlow()

    private val _specialPhotoLabel = MutableStateFlow("")
    val specialPhotoLabel: StateFlow<String> = _specialPhotoLabel.asStateFlow()

    private val _specialSurplusQuantity = MutableStateFlow("1")
    val specialSurplusQuantity: StateFlow<String> = _specialSurplusQuantity.asStateFlow()

    // 当前正在拍摄的表外盘盈记录 ID（连续拍同一盘盈物品多角度时自动归到同一条记录，切换/改名后新建）
    private var activeSurplusRecordId: String? = null

    private var lastRegeoLocation: Location? = null
    private var lastRegeoTimestamp: Long = 0L
    private var regeoJob: Job? = null

    init {
        viewModelScope.launch {
            while (isActive) {
                _currentTimeMillis.value = System.currentTimeMillis()
                delay(1000L)
            }
        }
    }

    // region 页面导航与项目管理

    fun goToProjectList() {
        _destination.value = AppDestination.ProjectList
    }

    fun openProject(projectId: String) {
        val project = _projects.value.find { it.id == projectId } ?: return
        _activeProjectId.value = project.id
        val firstSheet = project.sheets.firstOrNull()
        _activeSheetId.value = firstSheet?.id
        _activeItemId.value = firstSheet?.items?.firstOrNull { !it.counted }?.id
            ?: firstSheet?.items?.firstOrNull()?.id
        _destination.value = AppDestination.ProjectDetail(project.id)
    }

    fun openFreeCamera() {
        _activeProjectId.value = null
        _activeSheetId.value = null
        _activeItemId.value = null
        _activeSpecialType.value = null
        _specialPhotoLabel.value = ""
        _specialSurplusQuantity.value = "1"
        activeSurplusRecordId = null
        _multiShotOverride.value = null
        _freeMultiShotCount.value = 0
        _destination.value = AppDestination.Camera(projectId = null)
    }

    fun openProjectCamera(projectId: String, sheetId: String? = null, itemId: String? = null) {
        val project = _projects.value.find { it.id == projectId } ?: return
        _activeProjectId.value = project.id
        val targetSheet = sheetId?.let { sid -> project.sheets.find { it.id == sid } }
            ?: activeSheet.value?.takeIf { s -> project.sheets.any { it.id == s.id } }
            ?: project.sheets.firstOrNull()
        _activeSheetId.value = targetSheet?.id

        val targetItem = when {
            itemId != null -> targetSheet?.items?.find { it.id == itemId }
            else -> targetSheet?.items?.firstOrNull { !it.counted }
                ?: targetSheet?.items?.firstOrNull()
        }
        _activeItemId.value = targetItem?.id
        _activeSpecialType.value = null
        activeSurplusRecordId = null
        _multiShotOverride.value = null
        _freeMultiShotCount.value = 0
        updateConfig { it.copy(currentStatus = targetItem?.status ?: InventoryStatus.IN_STOCK) }
        _destination.value = AppDestination.Camera(projectId = project.id)
    }

    fun openProjectSpecialCamera(
        projectId: String,
        specialType: SpecialPhotoType,
        label: String = "",
        surplusQuantity: String = "1"
    ) {
        val project = _projects.value.find { it.id == projectId } ?: return
        _activeProjectId.value = project.id
        _activeSpecialType.value = specialType
        _specialPhotoLabel.value = label.trim()
        _specialSurplusQuantity.value = surplusQuantity.trim().ifBlank { "1" }
        activeSurplusRecordId = null
        _multiShotOverride.value = null
        _freeMultiShotCount.value = 0
        if (specialType == SpecialPhotoType.SURPLUS_ITEM) {
            updateConfig { it.copy(currentStatus = InventoryStatus.SURPLUS) }
        }
        _destination.value = AppDestination.Camera(projectId = project.id)
    }

    fun enterSpecialPhotoMode(
        specialType: SpecialPhotoType,
        label: String = "",
        surplusQuantity: String = "1"
    ) {
        _activeSpecialType.value = specialType
        _specialPhotoLabel.value = label.trim()
        _specialSurplusQuantity.value = surplusQuantity.trim().ifBlank { "1" }
        activeSurplusRecordId = null
        _multiShotOverride.value = null
        if (specialType == SpecialPhotoType.SURPLUS_ITEM) {
            updateConfig { it.copy(currentStatus = InventoryStatus.SURPLUS) }
        }
    }

    fun updateSpecialPhotoInfo(label: String, surplusQuantity: String = _specialSurplusQuantity.value) {
        _specialPhotoLabel.value = label.trim()
        _specialSurplusQuantity.value = surplusQuantity.trim().ifBlank { "1" }
        activeSurplusRecordId = null
    }

    fun exitSpecialPhotoMode() {
        _activeSpecialType.value = null
        activeSurplusRecordId = null
        _multiShotOverride.value = null
    }

    fun deleteSurplusRecord(projectId: String, recordId: String) {
        updateProject(projectId) { proj ->
            proj.copy(surplusRecords = proj.surplusRecords.filterNot { it.id == recordId })
        }
        _toastMessage.value = "已删除该条表外盘盈记录"
    }

    fun navigateBack(): Boolean {
        return when (val current = _destination.value) {
            is AppDestination.Camera -> {
                if (current.projectId != null) {
                    _destination.value = AppDestination.ProjectDetail(current.projectId)
                } else {
                    _destination.value = AppDestination.ProjectList
                }
                true
            }
            is AppDestination.ProjectDetail -> {
                _destination.value = AppDestination.ProjectList
                true
            }
            AppDestination.ProjectList -> false
        }
    }

    fun createProject(name: String, operatorName: String): InventoryProject {
        val cleanName = name.trim().ifBlank { "未命名盘点项目" }
        val cleanOp = operatorName.trim()
        val project = InventoryProject(
            id = UUID.randomUUID().toString(),
            name = cleanName,
            operatorName = cleanOp
        )
        persistProjects(listOf(project) + _projects.value)
        if (cleanOp.isNotEmpty()) {
            updateConfig { it.copy(operatorName = cleanOp) }
        }
        openProject(project.id)
        _toastMessage.value = "已创建项目「$cleanName」"
        return project
    }

    fun deleteProject(projectId: String) {
        val next = _projects.value.filterNot { it.id == projectId }
        persistProjects(next)
        if (_activeProjectId.value == projectId) {
            _activeProjectId.value = null
            _activeSheetId.value = null
            _activeItemId.value = null
            _destination.value = AppDestination.ProjectList
        }
        _toastMessage.value = "已删除盘点项目"
    }

    fun deleteSheetFromProject(projectId: String, sheetId: String) {
        updateProject(projectId) { proj ->
            proj.copy(sheets = proj.sheets.filterNot { it.id == sheetId })
        }
        if (_activeSheetId.value == sheetId) {
            val updated = _projects.value.find { it.id == projectId }
            val nextSheet = updated?.sheets?.firstOrNull()
            _activeSheetId.value = nextSheet?.id
            _activeItemId.value = nextSheet?.items?.firstOrNull { !it.counted }?.id
                ?: nextSheet?.items?.firstOrNull()?.id
        }
        _toastMessage.value = "已移除该工作表"
    }

    fun selectSheet(sheetId: String) {
        val proj = activeProject.value ?: return
        val sheet = proj.sheets.find { it.id == sheetId } ?: return
        _activeSpecialType.value = null
        activeSurplusRecordId = null
        _activeSheetId.value = sheet.id
        val first = sheet.items.firstOrNull { !it.counted } ?: sheet.items.firstOrNull()
        _activeItemId.value = first?.id
        _multiShotOverride.value = null
        _freeMultiShotCount.value = 0
        updateConfig { it.copy(currentStatus = first?.status ?: InventoryStatus.IN_STOCK) }
    }

    fun selectInventoryItem(item: InventoryItem?) {
        _activeSpecialType.value = null
        activeSurplusRecordId = null
        _activeItemId.value = item?.id
        _multiShotOverride.value = null
        _freeMultiShotCount.value = 0
        updateConfig { it.copy(currentStatus = item?.status ?: InventoryStatus.IN_STOCK) }
    }

    fun setMultiShotMode(enabled: Boolean) {
        val sheet = activeSheet.value
        val item = activeItem.value
        val targetQty = if (sheet != null && item != null) item.expectedQuantity(sheet.quantityCol) else 1
        val defaultMulti = targetQty > 1
        _multiShotOverride.value = if (enabled == defaultMulti) null else enabled
        if (!enabled) {
            _freeMultiShotCount.value = 0
        }
        _toastMessage.value = when {
            enabled -> "已切换为连拍模式：不限张数，拍完点「下一项」"
            else -> "已切换为单拍模式：拍 1 张即直接过账"
        }
    }

    /**
     * 多拍/连拍模式下，手动结束当前物品并跳到下一项未盘物品
     * （适用于数量>1时实盘不足提前结束，或数量=1手动多拍拍够后切下一项）
     */
    fun finishCurrentItemAndAdvance() {
        val proj = activeProject.value
        val sheet = activeSheet.value
        val item = activeItem.value

        if (proj == null || sheet == null || item == null) {
            // 自由模式多拍结束：编号自增并重置拍次
            if (_config.value.autoIncrementEnabled && _freeMultiShotCount.value > 0) {
                stepNumber(1)
            }
            _freeMultiShotCount.value = 0
            _multiShotOverride.value = null
            _toastMessage.value = "已完成当前组多拍，准备拍下一件"
            return
        }

        val cfg = _config.value
        val now = System.currentTimeMillis()
        val address = cfg.effectiveAddress(_locationState.value)
        val targetLabel = item.displayLabel(sheet)

        var updatedSheetSnapshot: InventorySheet? = null
        updateProject(proj.id) { p ->
            p.copy(
                sheets = p.sheets.map { s ->
                    if (s.id != sheet.id) s
                    else s.copy(
                        items = s.items.map { itItem ->
                            if (itItem.id != item.id) itItem
                            else itItem.copy(
                                counted = itItem.isEffectivelyCounted,
                                status = itItem.status ?: if (itItem.isEffectivelyCounted) cfg.currentStatus else null,
                                countedTimeMillis = itItem.countedTimeMillis ?: if (itItem.isEffectivelyCounted) now else null,
                                countedAddress = itItem.countedAddress.ifBlank { if (itItem.isEffectivelyCounted) address else "" },
                                countedRemark = itItem.countedRemark.ifBlank { if (itItem.isEffectivelyCounted) cfg.remark.trim() else "" }
                            )
                        }
                    ).also { updatedSheetSnapshot = it }
                }
            )
        }

        _multiShotOverride.value = null
        val sheetAfter = updatedSheetSnapshot ?: return
        val currentIdx = sheetAfter.items.indexOfFirst { it.id == item.id }
        val nextUncounted = sheetAfter.items.drop((currentIdx + 1).coerceAtLeast(0))
            .firstOrNull { !it.counted }
            ?: sheetAfter.items.firstOrNull { !it.counted }

        if (nextUncounted != null) {
            _activeItemId.value = nextUncounted.id
            updateConfig {
                it.copy(
                    currentStatus = InventoryStatus.IN_STOCK,
                    remark = if (it.clearRemarkAfterItem) "" else it.remark
                )
            }
            _toastMessage.value = "✓ $targetLabel 已完成 → 下一项：${nextUncounted.displayLabel(sheetAfter)}"
        } else {
            if (_config.value.clearRemarkAfterItem) {
                updateConfig { it.copy(remark = "") }
            }
            _toastMessage.value = "🎉 本表 ${sheetAfter.totalCount} 项已全部盘点完成！"
        }
    }

    fun selectRelativeItem(step: Int) {
        val sheet = activeSheet.value ?: return
        if (sheet.items.isEmpty()) return
        val currentIdx = sheet.items.indexOfFirst { it.id == _activeItemId.value }
        val nextIdx = if (currentIdx < 0) 0 else (currentIdx + step).coerceIn(0, sheet.items.lastIndex)
        selectInventoryItem(sheet.items[nextIdx])
    }

    fun updateSheetColumnsConfig(
        projectId: String,
        sheetId: String,
        watermarkCols: List<Int>,
        quantityCol: Int
    ) {
        val clean = watermarkCols.distinct()
        if (clean.isEmpty()) {
            _toastMessage.value = "请至少保留 1 个水印显示列"
            return
        }
        updateProject(projectId) { proj ->
            proj.copy(
                sheets = proj.sheets.map { s ->
                    if (s.id == sheetId) s.copy(watermarkCols = clean, quantityCol = quantityCol) else s
                }
            )
        }
        _toastMessage.value = "已更新水印列（${clean.size}列）与数量列设置"
    }

    // endregion

    // region 导入 Excel / CSV 与导出

    fun parseInventoryFileForProject(projectId: String, uri: Uri) {
        viewModelScope.launch {
            _isParsingFile.value = true
            try {
                val bundle = withContext(Dispatchers.IO) {
                    InventoryFileParser.parseFromUri(getApplication(), uri)
                }
                _pendingImport.value = projectId to bundle
            } catch (e: Exception) {
                _toastMessage.value = "解析失败：${e.localizedMessage ?: "无法读取该文件"}"
            } finally {
                _isParsingFile.value = false
            }
        }
    }

    fun dismissPendingImport() {
        _pendingImport.value = null
    }

    fun confirmImportSections(
        projectId: String,
        sourceFileName: String,
        plans: List<SectionImportPlan>
    ) {
        if (plans.isEmpty()) {
            _toastMessage.value = "请至少勾选 1 张要导入的工作表"
            return
        }
        viewModelScope.launch {
            try {
                val createdSheets = withContext(Dispatchers.IO) {
                    plans.map { plan ->
                        val primaryNameCol = plan.nameCols.firstOrNull() ?: 0
                        InventoryFileParser.createInventorySheet(
                            sectionTitle = plan.section.title,
                            sourceFileName = sourceFileName,
                            rawRows = plan.section.rawRows,
                            headerRow1Based = plan.headerRow1Based,
                            startDataRow1Based = plan.startDataRow1Based,
                            nameCol = primaryNameCol,
                            nameCols = plan.nameCols,
                            prefixCol = plan.prefixCol,
                            quantityCol = plan.quantityCol,
                            watermarkCols = plan.watermarkCols
                        )
                    }
                }
                updateProject(projectId) { proj ->
                    proj.copy(sheets = proj.sheets + createdSheets)
                }
                _pendingImport.value = null
                val firstNew = createdSheets.first()
                _activeProjectId.value = projectId
                _activeSheetId.value = firstNew.id
                _activeItemId.value = firstNew.items.firstOrNull()?.id
                val totalNewItems = createdSheets.sumOf { it.totalCount }
                _toastMessage.value = "已导入 ${createdSheets.size} 张表，共 $totalNewItems 项物品"
            } catch (e: Exception) {
                _toastMessage.value = e.localizedMessage ?: "导入表格失败"
            }
        }
    }

    fun exportCurrentSheetCsv(projectId: String, sheetId: String, onExported: (File) -> Unit) {
        val project = _projects.value.find { it.id == projectId } ?: return
        val sheet = project.sheets.find { it.id == sheetId } ?: return
        viewModelScope.launch {
            try {
                val file = withContext(Dispatchers.IO) {
                    inventoryRepository.exportSheetCsv(project, sheet)
                }
                onExported(file)
            } catch (e: Exception) {
                _toastMessage.value = "导出失败：${e.localizedMessage ?: "未知错误"}"
            }
        }
    }

    fun exportProjectMergedCsv(projectId: String, onExported: (File) -> Unit) {
        val project = _projects.value.find { it.id == projectId } ?: return
        if (project.sheets.isEmpty() && project.surplusRecords.isEmpty()) {
            _toastMessage.value = "该项目还没有盘点表或盘盈记录"
            return
        }
        viewModelScope.launch {
            try {
                val file = withContext(Dispatchers.IO) {
                    inventoryRepository.exportProjectMergedCsv(project)
                }
                onExported(file)
            } catch (e: Exception) {
                _toastMessage.value = "导出失败：${e.localizedMessage ?: "未知错误"}"
            }
        }
    }

    fun exportProjectZip(projectId: String, onExported: (ZipExportResult) -> Unit) {
        val project = _projects.value.find { it.id == projectId } ?: return
        if (project.sheets.isEmpty() && project.surplusRecords.isEmpty() && project.photos.isEmpty()) {
            _toastMessage.value = "该项目暂无表格和照片可导出"
            return
        }
        viewModelScope.launch {
            _exportProgressText.value = "正在打包表格与照片…"
            try {
                val result = withContext(Dispatchers.IO) {
                    inventoryRepository.exportProjectZip(project) { done, total ->
                        _exportProgressText.value = "正在打包照片（$done / $total）…"
                    }
                }
                val skipNote = if (result.skippedPhotoCount > 0) {
                    "（${result.skippedPhotoCount} 张已在相册中被删除，已自动跳过）"
                } else {
                    ""
                }
                val dlNote = if (result.savedToDownloads) "，并已存入「下载/盘点水印相机」" else ""
                _toastMessage.value = "打包完成：含 ${result.exportedPhotoCount} 张照片$dlNote$skipNote"
                onExported(result)
            } catch (e: Exception) {
                _toastMessage.value = "打包失败：${e.localizedMessage ?: "未知错误"}"
            } finally {
                _exportProgressText.value = null
            }
        }
    }

    // endregion

    // region 定位与逆地理编码

    fun startLocationTracking() {
        if (!locationTracker.hasLocationPermission()) {
            _locationState.update { it.copy(isLoading = false, statusMessage = "请授予位置权限以自动获取地址") }
            return
        }
        refreshLocation(forceRegeo = true)
        locationTracker.startUpdates { location ->
            handleLocationUpdate(location, forceRegeo = false)
        }
    }

    fun stopLocationTracking() {
        locationTracker.stopUpdates()
    }

    fun refreshLocation(forceRegeo: Boolean = true) {
        if (!locationTracker.hasLocationPermission()) {
            _locationState.update { it.copy(isLoading = false, statusMessage = "未获得位置权限") }
            return
        }
        _locationState.update { it.copy(isLoading = true, statusMessage = "正在定位…") }
        locationTracker.requestSingleRefresh(
            onLocation = { location -> handleLocationUpdate(location, forceRegeo = forceRegeo) },
            onError = { error -> _locationState.update { it.copy(isLoading = false, statusMessage = error) } }
        )
    }

    private fun handleLocationUpdate(location: Location, forceRegeo: Boolean) {
        val gcj = CoordTransform.wgs84ToGcj02(location.latitude, location.longitude)
        _locationState.update {
            it.copy(
                latitudeWgs84 = location.latitude,
                longitudeWgs84 = location.longitude,
                latitudeGcj02 = gcj.latitude,
                longitudeGcj02 = gcj.longitude,
                accuracyMeters = location.accuracy
            )
        }

        val now = System.currentTimeMillis()
        val prev = lastRegeoLocation
        val movedEnough = prev == null || prev.distanceTo(location) >= 25f
        val expired = (now - lastRegeoTimestamp) >= 30_000L
        val missingAddress = _locationState.value.resolvedAddress.isBlank()

        if (!forceRegeo && !movedEnough && !expired && !missingAddress) {
            _locationState.update { it.copy(isLoading = false) }
            return
        }

        lastRegeoLocation = location
        lastRegeoTimestamp = now

        regeoJob?.cancel()
        regeoJob = viewModelScope.launch {
            _locationState.update { it.copy(isLoading = true, statusMessage = "正在解析地址…") }
            val result = amapRegeoClient.reverseGeocode(
                gcjLat = gcj.latitude,
                gcjLng = gcj.longitude,
                wgsLat = location.latitude,
                wgsLng = location.longitude,
                amapWebKey = _config.value.amapWebKey
            )
            _locationState.update { state ->
                val resolved = result.address.ifBlank { state.resolvedAddress }
                val message = when {
                    result.address.isNotBlank() && result.errorHint != null ->
                        "${result.source}解析（提示：${result.errorHint}）"
                    result.address.isNotBlank() -> "${result.source}已更新"
                    result.errorHint != null -> result.errorHint
                    else -> "地址解析失败"
                }
                state.copy(
                    resolvedAddress = resolved,
                    poiName = result.poiName.ifBlank { state.poiName },
                    sourceLabel = result.source.ifBlank { state.sourceLabel },
                    isLoading = false,
                    statusMessage = message
                )
            }
        }
    }

    // endregion

    // region 拍照、勾销与照片归档

    fun markCurrentItemWithoutPhoto() {
        val proj = activeProject.value ?: return
        val sheet = activeSheet.value ?: return
        val item = activeItem.value ?: return
        val cfg = _config.value
        val now = System.currentTimeMillis()
        val address = cfg.effectiveAddress(_locationState.value)

        markItemCounted(
            projectId = proj.id,
            sheetId = sheet.id,
            itemId = item.id,
            status = cfg.currentStatus,
            timeMillis = now,
            address = address,
            remark = cfg.remark.trim(),
            photoUri = null,
            photoFileName = null
        )
    }

    fun resetItemCounted(projectId: String, sheetId: String, itemId: String) {
        updateProject(projectId) { proj ->
            proj.copy(
                sheets = proj.sheets.map { s ->
                    if (s.id != sheetId) s
                    else s.copy(
                        items = s.items.map { item ->
                            if (item.id != itemId) item
                            else item.copy(
                                counted = false,
                                status = null,
                                countedTimeMillis = null,
                                countedAddress = "",
                                countedRemark = "",
                                photoFileNames = emptyList()
                            )
                        }
                    )
                },
                // 同步移除该项目相册中对该条目的旧绑定记录（系统相册原图不受影响），确保照片张数与清单一致
                photos = proj.photos.filterNot { it.sheetId == sheetId && it.itemId == itemId }
            )
        }
        _toastMessage.value = "已重置为待盘状态"
    }

    fun processCapturedPhoto(tempFile: File) {
        if (_isCapturing.value) {
            tempFile.delete()
            return
        }
        val snapshotConfig = _config.value
        val snapshotLocation = _locationState.value
        val snapshotProject = activeProject.value
        val snapshotSheet = activeSheet.value
        val snapshotItem = activeItem.value
        val snapshotSpecialType = _activeSpecialType.value
        val snapshotSpecialLabel = _specialPhotoLabel.value.trim()
        val snapshotSpecialQty = _specialSurplusQuantity.value.trim().ifBlank { "1" }
        val multiOverride = _multiShotOverride.value
        val captureTime = System.currentTimeMillis()

        val targetQty = if (snapshotSpecialType == null && snapshotSheet != null && snapshotItem != null) {
            snapshotItem.expectedQuantity(snapshotSheet.quantityCol)
        } else {
            1
        }
        // 数量 > 1 默认连拍；用户点切「单拍」时强制单拍；数量 = 1 默认单拍，用户可点切「多拍」
        val isMultiShotMode = multiOverride ?: (targetQty > 1)

        val nextShotIndex: Int? = when {
            snapshotSpecialType != null -> null
            !isMultiShotMode -> null
            snapshotItem != null -> snapshotItem.photoFileNames.size + 1
            else -> _freeMultiShotCount.value + 1
        }
        // 连拍不强制绑定目标张数，水印仅显示「第 N 张」，拍几张由用户自主决定
        val shotTargetForWatermark: Int? = null

        viewModelScope.launch {
            _isCapturing.value = true
            try {
                val result = withContext(Dispatchers.IO) {
                    WatermarkRenderer.renderAndSave(
                        context = getApplication(),
                        rawPhotoFile = tempFile,
                        config = snapshotConfig,
                        locationState = snapshotLocation,
                        captureTimeMillis = captureTime,
                        activeProject = snapshotProject,
                        activeSheet = if (snapshotSpecialType == null) snapshotSheet else null,
                        activeItem = if (snapshotSpecialType == null) snapshotItem else null,
                        multiShotIndex = nextShotIndex,
                        multiShotTarget = shotTargetForWatermark,
                        specialType = snapshotSpecialType,
                        specialLabel = snapshotSpecialLabel,
                        specialQuantity = snapshotSpecialQty
                    )
                }
                _lastSavedUri.value = result.uri
                recordSuccessfulCapture(snapshotConfig, if (snapshotSpecialType == null) snapshotItem else null, isMultiShotMode || snapshotSpecialType != null)

                val address = snapshotConfig.effectiveAddress(snapshotLocation)
                if (snapshotProject != null && snapshotSpecialType != null) {
                    val itemLabel = when {
                        snapshotSpecialLabel.isNotEmpty() -> "${snapshotSpecialType.label} · $snapshotSpecialLabel"
                        else -> snapshotSpecialType.label
                    }
                    val photoRecord = ProjectPhotoRecord(
                        id = UUID.randomUUID().toString(),
                        uriString = result.uri.toString(),
                        fileName = result.fileName,
                        sheetId = null,
                        sheetName = snapshotSpecialType.folderName,
                        itemId = null,
                        itemLabel = itemLabel,
                        status = if (snapshotSpecialType == SpecialPhotoType.SURPLUS_ITEM) InventoryStatus.SURPLUS else null,
                        specialType = snapshotSpecialType,
                        timestampMillis = captureTime,
                        address = address,
                        remark = snapshotConfig.remark.trim()
                    )
                    var appendedPhotoCount = 1
                    updateProject(snapshotProject.id) { proj ->
                        val nextSurplus = if (snapshotSpecialType == SpecialPhotoType.SURPLUS_ITEM) {
                            val existingId = activeSurplusRecordId
                            val existing = existingId?.let { id -> proj.surplusRecords.find { it.id == id } }
                            if (existing != null) {
                                appendedPhotoCount = existing.photoFileNames.size + 1
                                proj.surplusRecords.map { rec ->
                                    if (rec.id != existing.id) rec
                                    else rec.copy(
                                        photoFileNames = rec.photoFileNames + result.fileName,
                                        remark = snapshotConfig.remark.trim().ifBlank { rec.remark }
                                    )
                                }
                            } else {
                                val newId = UUID.randomUUID().toString()
                                activeSurplusRecordId = newId
                                val newSurplus = SurplusRecord(
                                    id = newId,
                                    itemName = snapshotSpecialLabel.ifBlank { "未命名盘盈物品" },
                                    quantity = snapshotSpecialQty,
                                    remark = snapshotConfig.remark.trim(),
                                    address = address,
                                    timestampMillis = captureTime,
                                    photoFileNames = listOf(result.fileName)
                                )
                                listOf(newSurplus) + proj.surplusRecords
                            }
                        } else {
                            proj.surplusRecords
                        }
                        proj.copy(
                            surplusRecords = nextSurplus,
                            photos = listOf(photoRecord) + proj.photos
                        )
                    }
                    if (snapshotConfig.clearRemarkAfterItem) {
                        updateConfig { it.copy(remark = "") }
                    }
                    _toastMessage.value = if (snapshotSpecialType == SpecialPhotoType.SURPLUS_ITEM && appendedPhotoCount > 1) {
                        "✓ 已追加第 $appendedPhotoCount 张到盘盈「${snapshotSpecialLabel.ifBlank { "未命名盘盈物品" }}」"
                    } else {
                        "✓ 已保存「$itemLabel」到项目相册"
                    }
                } else if (snapshotProject == null && snapshotSpecialType != null) {
                    val itemLabel = if (snapshotSpecialLabel.isNotEmpty()) {
                        "${snapshotSpecialType.label} · $snapshotSpecialLabel"
                    } else {
                        snapshotSpecialType.label
                    }
                    if (snapshotConfig.clearRemarkAfterItem) {
                        updateConfig { it.copy(remark = "") }
                    }
                    _toastMessage.value = "✓ 已保存「$itemLabel」至相册"
                } else if (snapshotProject != null && snapshotSheet != null && snapshotItem != null) {
                    markItemCounted(
                        projectId = snapshotProject.id,
                        sheetId = snapshotSheet.id,
                        itemId = snapshotItem.id,
                        status = snapshotConfig.currentStatus,
                        timeMillis = captureTime,
                        address = address,
                        remark = snapshotConfig.remark.trim(),
                        photoUri = result.uri,
                        photoFileName = result.fileName,
                        isMultiShotMode = isMultiShotMode
                    )
                } else if (snapshotProject != null) {
                    val photoRecord = ProjectPhotoRecord(
                        id = UUID.randomUUID().toString(),
                        uriString = result.uri.toString(),
                        fileName = result.fileName,
                        sheetId = snapshotSheet?.id,
                        sheetName = snapshotSheet?.name ?: "表外拍摄",
                        itemId = null,
                        itemLabel = snapshotConfig.freeItemName.ifBlank { "表外物品" },
                        status = snapshotConfig.currentStatus,
                        timestampMillis = captureTime,
                        address = address,
                        remark = snapshotConfig.remark.trim()
                    )
                    updateProject(snapshotProject.id) { proj ->
                        proj.copy(photos = listOf(photoRecord) + proj.photos)
                    }
                    if (isMultiShotMode) {
                        val nextCount = _freeMultiShotCount.value + 1
                        _freeMultiShotCount.value = nextCount
                        _toastMessage.value = "已保存第 $nextCount 张到项目「${snapshotProject.name}」（多拍中）"
                    } else {
                        _toastMessage.value = "已保存到项目「${snapshotProject.name}」"
                    }
                } else {
                    if (isMultiShotMode) {
                        val nextCount = _freeMultiShotCount.value + 1
                        _freeMultiShotCount.value = nextCount
                        _toastMessage.value = "已保存第 $nextCount 张至相册（多拍中，拍完点「完成」）"
                    } else {
                        val badge = if (snapshotConfig.autoIncrementEnabled) {
                            "（${snapshotConfig.formattedNumber()}）"
                        } else {
                            ""
                        }
                        _toastMessage.value = "已保存至相册$badge"
                    }
                }
            } catch (e: Exception) {
                _toastMessage.value = "保存失败：${e.localizedMessage ?: "未知错误"}"
            } finally {
                tempFile.delete()
                _isCapturing.value = false
            }
        }
    }

    private fun markItemCounted(
        projectId: String,
        sheetId: String,
        itemId: String,
        status: InventoryStatus,
        timeMillis: Long,
        address: String,
        remark: String,
        photoUri: Uri?,
        photoFileName: String?,
        isMultiShotMode: Boolean = false
    ) {
        var targetLabel = ""
        var newPhotoCount = 0
        var updatedSheetSnapshot: InventorySheet? = null

        updateProject(projectId) { proj ->
            val targetSheet = proj.sheets.find { it.id == sheetId }
            val updatedSheets = proj.sheets.map { s ->
                if (s.id != sheetId) s
                else {
                    val newItems = s.items.map { item ->
                        if (item.id != itemId) item
                        else {
                            targetLabel = item.displayLabel(s)
                            val nextPhotos = if (photoFileName != null) {
                                item.photoFileNames + photoFileName
                            } else {
                                item.photoFileNames
                            }
                            newPhotoCount = nextPhotos.size
                            item.copy(
                                counted = true,
                                status = status,
                                countedTimeMillis = timeMillis,
                                countedAddress = address,
                                countedRemark = remark,
                                photoFileNames = nextPhotos
                            )
                        }
                    }
                    s.copy(items = newItems).also { updatedSheetSnapshot = it }
                }
            }

            val nextPhotosList = if (photoUri != null && photoFileName != null) {
                val record = ProjectPhotoRecord(
                    id = UUID.randomUUID().toString(),
                    uriString = photoUri.toString(),
                    fileName = photoFileName,
                    sheetId = sheetId,
                    sheetName = targetSheet?.name.orEmpty(),
                    itemId = itemId,
                    itemLabel = targetLabel.ifBlank { "盘点物品" },
                    status = status,
                    timestampMillis = timeMillis,
                    address = address,
                    remark = remark
                )
                listOf(record) + proj.photos
            } else {
                proj.photos
            }

            proj.copy(sheets = updatedSheets, photos = nextPhotosList)
        }

        val sheetAfter = updatedSheetSnapshot ?: return

        // 1. 连拍/多拍模式（无论表内数量是 1 还是多个）：不限制张数，停留在当前物品继续拍，拍完由用户点「下一项」
        if (photoFileName != null && isMultiShotMode) {
            _toastMessage.value = "✓ $targetLabel 已拍第 $newPhotoCount 张（连拍中，拍完点「下一项」）"
            return
        }

        // 2. 单拍完成 / 免拍直接标记盘亏：复位覆盖状态并按设置决定是否自动跳下一项
        _multiShotOverride.value = null
        if (_config.value.autoAdvanceToNext) {
            val currentIdx = sheetAfter.items.indexOfFirst { it.id == itemId }
            val nextUncounted = sheetAfter.items.drop((currentIdx + 1).coerceAtLeast(0))
                .firstOrNull { !it.counted }
                ?: sheetAfter.items.firstOrNull { !it.counted }

            if (nextUncounted != null) {
                _activeItemId.value = nextUncounted.id
                updateConfig {
                    it.copy(
                        currentStatus = InventoryStatus.IN_STOCK,
                        remark = if (it.clearRemarkAfterItem) "" else it.remark
                    )
                }
                val actionLabel = if (photoFileName == null) "已标记(${status.label})" else "已拍并过账"
                _toastMessage.value = "✓ $targetLabel $actionLabel → 下一项：${nextUncounted.displayLabel(sheetAfter)}"
            } else {
                if (_config.value.clearRemarkAfterItem) {
                    updateConfig { it.copy(remark = "") }
                }
                _toastMessage.value = "🎉 本表 ${sheetAfter.totalCount} 项已全部盘点完成！"
            }
        } else {
            if (_config.value.clearRemarkAfterItem) {
                updateConfig { it.copy(remark = "") }
            }
            val actionLabel = if (photoFileName == null) "已标记为 ${status.label}" else "已保存并标为已盘"
            _toastMessage.value = "✓ $targetLabel $actionLabel"
        }
    }

    private fun recordSuccessfulCapture(
        capturedConfig: WatermarkConfig,
        capturedItem: InventoryItem?,
        manualMultiShot: Boolean
    ) {
        updateConfig { current ->
            val trimmedRemark = capturedConfig.remark.trim()
            val updatedRecent = if (trimmedRemark.isNotEmpty()) {
                (listOf(trimmedRemark) + current.recentRemarks.filterNot { it == trimmedRemark })
                    .take(8)
            } else {
                current.recentRemarks
            }
            val nextNumber = if (current.autoIncrementEnabled && capturedItem == null && !manualMultiShot) {
                current.currentNumber + 1
            } else {
                current.currentNumber
            }
            val shouldClearFreeRemark = capturedItem == null && !manualMultiShot && current.clearRemarkAfterItem
            current.copy(
                currentNumber = nextNumber,
                recentRemarks = updatedRecent,
                remark = if (shouldClearFreeRemark) "" else current.remark
            )
        }
    }

    // endregion

    // region 配置更新辅助方法

    fun consumeToast() {
        _toastMessage.value = null
    }

    fun updateTitle(title: String) = updateConfig { it.copy(title = title) }
    fun setShowTitle(show: Boolean) = updateConfig { it.copy(showTitle = show) }
    fun updateOperatorName(name: String) = updateConfig { it.copy(operatorName = name) }
    fun setShowOperator(show: Boolean) = updateConfig { it.copy(showOperator = show) }
    fun setShowItemName(show: Boolean) = updateConfig { it.copy(showItemName = show) }
    fun updateFreeItemName(name: String) = updateConfig { it.copy(freeItemName = name) }
    fun setShowStatus(show: Boolean) = updateConfig { it.copy(showStatus = show) }
    fun setCurrentStatus(status: InventoryStatus) = updateConfig { it.copy(currentStatus = status) }
    fun setAutoAdvanceToNext(enabled: Boolean) = updateConfig { it.copy(autoAdvanceToNext = enabled) }
    fun setShowShotProgress(show: Boolean) = updateConfig { it.copy(showShotProgress = show) }
    fun updateRemark(remark: String) = updateConfig { it.copy(remark = remark) }
    fun setShowRemark(show: Boolean) = updateConfig { it.copy(showRemark = show) }
    fun setClearRemarkAfterItem(clear: Boolean) = updateConfig { it.copy(clearRemarkAfterItem = clear) }

    fun addQuickRemarkPreset(phrase: String) {
        val clean = phrase.trim()
        if (clean.isEmpty()) return
        updateConfig { current ->
            if (current.quickRemarkPresets.contains(clean)) current
            else current.copy(quickRemarkPresets = listOf(clean) + current.quickRemarkPresets)
        }
    }

    fun removeQuickRemarkPreset(phrase: String) {
        updateConfig { current ->
            current.copy(quickRemarkPresets = current.quickRemarkPresets.filterNot { it == phrase })
        }
    }
    fun setShowTime(show: Boolean) = updateConfig { it.copy(showTime = show) }
    fun setTimeFormat(option: TimeFormatOption) = updateConfig { it.copy(timeFormat = option) }
    fun setShowAddress(show: Boolean) = updateConfig { it.copy(showAddress = show) }
    fun setShowCoordinates(show: Boolean) = updateConfig { it.copy(showCoordinates = show) }
    fun setAutoIncrementEnabled(enabled: Boolean) = updateConfig { it.copy(autoIncrementEnabled = enabled) }
    fun setNumberPrefix(prefix: String) = updateConfig { it.copy(numberPrefix = prefix) }
    fun setCurrentNumber(number: Int) = updateConfig { it.copy(currentNumber = number.coerceAtLeast(0)) }
    fun stepNumber(delta: Int) = updateConfig { it.copy(currentNumber = (it.currentNumber + delta).coerceAtLeast(0)) }
    fun resetNumber() = updateConfig { it.copy(currentNumber = 1) }
    fun setNumberDigits(digits: Int) = updateConfig { it.copy(numberDigits = digits.coerceIn(1, 6)) }

    fun setManualAddress(address: String, lock: Boolean = _config.value.manualAddressLocked) {
        updateConfig {
            it.copy(
                manualAddress = address,
                manualAddressLocked = if (address.isBlank()) false else lock
            )
        }
    }

    fun setManualAddressLocked(locked: Boolean) {
        updateConfig { current ->
            val addr = if (locked && current.manualAddress.isBlank()) {
                _locationState.value.resolvedAddress
            } else {
                current.manualAddress
            }
            current.copy(manualAddressLocked = locked, manualAddress = addr)
        }
    }

    fun useAutoAddress() {
        updateConfig { it.copy(manualAddress = "", manualAddressLocked = false) }
        refreshLocation(forceRegeo = true)
    }

    fun addFavoriteAddress(address: String) {
        val clean = address.trim()
        if (clean.isEmpty()) return
        updateConfig { current ->
            val next = (listOf(clean) + current.favoriteAddresses.filterNot { it == clean }).take(12)
            current.copy(favoriteAddresses = next)
        }
    }

    fun removeFavoriteAddress(address: String) {
        updateConfig { current ->
            current.copy(favoriteAddresses = current.favoriteAddresses.filterNot { it == address })
        }
    }

    fun setStyle(style: WatermarkStyle) = updateConfig { it.copy(style = style) }
    fun setPosition(position: WatermarkPosition) = updateConfig { it.copy(position = position) }
    fun setFontScale(scale: Float) = updateConfig { it.copy(fontScale = scale.coerceIn(0.6f, 1.6f)) }
    fun setBgAlpha(alpha: Float) = updateConfig { it.copy(bgAlpha = alpha.coerceIn(0f, 0.85f)) }
    fun setAccentColor(option: AccentColorOption) = updateConfig { it.copy(accentColor = option) }

    fun setAmapWebKey(key: String) {
        val trimmed = key.trim()
        updateConfig { it.copy(amapWebKey = trimmed) }
        if (trimmed.isNotEmpty()) refreshLocation(forceRegeo = true)
    }

    private fun updateProject(
        projectId: String,
        transform: (InventoryProject) -> InventoryProject
    ) {
        val updated = _projects.value.map { proj ->
            if (proj.id == projectId) transform(proj) else proj
        }
        persistProjects(updated)
    }

    private fun persistProjects(projects: List<InventoryProject>) {
        _projects.value = projects
        viewModelScope.launch(Dispatchers.IO) {
            inventoryRepository.saveProjects(projects)
        }
    }

    private fun updateConfig(transform: (WatermarkConfig) -> WatermarkConfig) {
        _config.update { old ->
            val updated = transform(old)
            preferences.save(updated)
            updated
        }
    }

    override fun onCleared() {
        super.onCleared()
        locationTracker.stopUpdates()
    }

    // endregion
}
