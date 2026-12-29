package com.inventory.watermarkcamera.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inventory.watermarkcamera.data.InventoryFileParser
import com.inventory.watermarkcamera.model.InventoryItem
import com.inventory.watermarkcamera.model.ParsedFileBundle
import com.inventory.watermarkcamera.model.ParsedTableSection
import com.inventory.watermarkcamera.model.SectionImportPlan

private enum class RowPickTarget {
    HEADER,
    START_DATA
}

private data class SheetDraftConfig(
    val headerRow1Based: Int,
    val startDataRow1Based: Int,
    val nameCols: List<Int>,
    val prefixCol: Int,
    val quantityCol: Int,
    val watermarkCols: List<Int>
)

@Composable
fun ImportPreviewDialog(
    bundle: ParsedFileBundle,
    onConfirm: (plans: List<SectionImportPlan>) -> Unit,
    onDismiss: () -> Unit
) {
    if (bundle.sections.isEmpty()) {
        LaunchedEffect(bundle) { onDismiss() }
        return
    }

    val hasMultipleSheets = bundle.sections.size > 1

    // 默认勾选第一张表；用户可在工作表列表自由勾/取消任意 Sheet
    var selectedSectionIds by remember(bundle) {
        mutableStateOf(setOf(bundle.sections.first().id))
    }

    // null 表示处于「工作表勾选列表页」；非 null 表示已跳转进入对应工作表的「行/列配置页」
    var activeConfigSectionId by remember(bundle) {
        mutableStateOf(if (hasMultipleSheets) null else bundle.sections.first().id)
    }

    // 记录哪些工作表已经点进去确认/配置过（或已通过一键同步应用）
    var configuredSectionIds by remember(bundle) {
        mutableStateOf(if (hasMultipleSheets) emptySet() else setOf(bundle.sections.first().id))
    }

    // 每张工作表各自保留独立的自动识别与用户自定义配置，互不干扰
    var configsBySection by remember(bundle) {
        mutableStateOf(
            bundle.sections.associate { sec ->
                sec.id to defaultDraftConfig(sec)
            }
        )
    }

    var syncedBannerText by remember(bundle) { mutableStateOf<String?>(null) }

    // 进入某张工作表的配置页时，标记为已进入配置并重置同步提示
    LaunchedEffect(activeConfigSectionId) {
        syncedBannerText = null
        activeConfigSectionId?.let { id ->
            configuredSectionIds = configuredSectionIds + id
        }
    }

    // 系统返回键：在工作表配置页返回工作表列表；在列表页（或单表页）直接退出导入
    BackHandler(enabled = true) {
        if (hasMultipleSheets && activeConfigSectionId != null) {
            activeConfigSectionId = null
        } else {
            onDismiss()
        }
    }

    val sectionsToImport = remember(bundle, selectedSectionIds) {
        bundle.sections.filter { it.id in selectedSectionIds }
    }

    val submitImport: () -> Unit = {
        val plans = sectionsToImport.map { sec ->
            val cfg = configsBySection[sec.id] ?: defaultDraftConfig(sec)
            val safeNameCols = cfg.nameCols.ifEmpty { listOf(0) }
            val safeWmCols = cfg.watermarkCols.ifEmpty { safeNameCols }
            SectionImportPlan(
                section = sec,
                headerRow1Based = cfg.headerRow1Based,
                startDataRow1Based = cfg.startDataRow1Based,
                nameCols = safeNameCols,
                prefixCol = cfg.prefixCol,
                quantityCol = cfg.quantityCol,
                watermarkCols = safeWmCols
            )
        }
        onConfirm(plans)
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        AnimatedContent(
            targetState = activeConfigSectionId,
            transitionSpec = {
                val goingBackToList = initialState != null && targetState == null
                if (goingBackToList) {
                    (slideInHorizontally(animationSpec = tween(220)) { -it / 3 } + fadeIn(tween(180)))
                        .togetherWith(slideOutHorizontally(animationSpec = tween(220)) { it / 3 } + fadeOut(tween(150)))
                } else {
                    (slideInHorizontally(animationSpec = tween(220)) { it / 3 } + fadeIn(tween(180)))
                        .togetherWith(slideOutHorizontally(animationSpec = tween(220)) { -it / 4 } + fadeOut(tween(150)))
                }
            },
            label = "import_page_transition"
        ) { targetSectionId ->
            if (targetSectionId == null) {
                SheetSelectionPage(
                    bundle = bundle,
                    selectedSectionIds = selectedSectionIds,
                    configuredSectionIds = configuredSectionIds,
                    configsBySection = configsBySection,
                    onToggleSelect = { secId ->
                        selectedSectionIds = if (secId in selectedSectionIds) {
                            selectedSectionIds - secId
                        } else {
                            selectedSectionIds + secId
                        }
                    },
                    onSelectAll = {
                        selectedSectionIds = bundle.sections.map { it.id }.toSet()
                    },
                    onClearAll = {
                        selectedSectionIds = emptySet()
                    },
                    onOpenSheetConfig = { secId ->
                        activeConfigSectionId = secId
                    },
                    onConfirmImport = submitImport,
                    onDismiss = onDismiss
                )
            } else {
                val section = bundle.sections.find { it.id == targetSectionId } ?: bundle.sections.first()
                val sectionIndex = bundle.sections.indexOfFirst { it.id == section.id }.coerceAtLeast(0)
                val currentConfig = configsBySection[section.id] ?: defaultDraftConfig(section)
                val isCurrentChecked = section.id in selectedSectionIds

                // 寻找下一张「已勾选但尚未点进配置」的工作表，方便多表连续配置
                val nextUnconfiguredChecked = remember(
                    bundle,
                    selectedSectionIds,
                    configuredSectionIds,
                    section.id
                ) {
                    if (!hasMultipleSheets) null
                    else {
                        val checkedList = bundle.sections.filter { it.id in selectedSectionIds }
                        val curIdx = checkedList.indexOfFirst { it.id == section.id }
                        val ordered = if (curIdx >= 0) {
                            checkedList.drop(curIdx + 1) + checkedList.take(curIdx)
                        } else {
                            checkedList
                        }
                        ordered.firstOrNull { it.id != section.id && it.id !in configuredSectionIds }
                    }
                }

                SheetConfigPage(
                    bundle = bundle,
                    section = section,
                    sectionIndex = sectionIndex,
                    hasMultipleSheets = hasMultipleSheets,
                    isCurrentChecked = isCurrentChecked,
                    selectedCount = selectedSectionIds.size,
                    config = currentConfig,
                    nextUnconfiguredChecked = nextUnconfiguredChecked,
                    syncedBannerText = syncedBannerText,
                    onUpdateConfig = { transform ->
                        syncedBannerText = null
                        val cur = configsBySection[section.id] ?: defaultDraftConfig(section)
                        configsBySection = configsBySection + (section.id to transform(cur))
                    },
                    onToggleCurrentChecked = {
                        selectedSectionIds = if (isCurrentChecked) {
                            selectedSectionIds - section.id
                        } else {
                            selectedSectionIds + section.id
                        }
                    },
                    onSyncToOtherSelected = {
                        val src = configsBySection[section.id] ?: currentConfig
                        val updated = configsBySection.toMutableMap()
                        val targetIds = mutableSetOf<String>()
                        bundle.sections.filter { it.id in selectedSectionIds }.forEach { targetSec ->
                            val maxRow = targetSec.rawRows.size.coerceAtLeast(1)
                            val maxCol = (targetSec.rawRows.maxOfOrNull { it.size } ?: 1).coerceAtLeast(1)
                            val safeHeader = src.headerRow1Based.coerceIn(0, maxRow)
                            val safeStart = src.startDataRow1Based.coerceIn(1, maxRow)
                            val safeNames = src.nameCols.filter { it in 0 until maxCol }.ifEmpty { listOf(0) }
                            val safePrefix = if (src.prefixCol in 0 until maxCol) src.prefixCol else -1
                            val safeQty = if (src.quantityCol in 0 until maxCol) src.quantityCol else -1
                            val safeWm = src.watermarkCols.filter { it in 0 until maxCol }.ifEmpty { safeNames }
                            updated[targetSec.id] = SheetDraftConfig(
                                headerRow1Based = safeHeader,
                                startDataRow1Based = safeStart,
                                nameCols = safeNames,
                                prefixCol = safePrefix,
                                quantityCol = safeQty,
                                watermarkCols = safeWm
                            )
                            targetIds += targetSec.id
                        }
                        configsBySection = updated
                        configuredSectionIds = configuredSectionIds + targetIds
                        syncedBannerText = "✓ 已将「${section.title}」的行列配置同步到全部 ${targetIds.size} 张已选表"
                    },
                    onCheckAndReturnToList = {
                        selectedSectionIds = selectedSectionIds + section.id
                        configuredSectionIds = configuredSectionIds + section.id
                        activeConfigSectionId = null
                    },
                    onGoToNextSheet = { nextId ->
                        activeConfigSectionId = nextId
                    },
                    onBackToSheetList = {
                        activeConfigSectionId = null
                    },
                    onConfirmImport = submitImport,
                    onDismiss = onDismiss
                )
            }
        }
    }
}

private fun defaultDraftConfig(sec: ParsedTableSection): SheetDraftConfig {
    val s = InventoryFileParser.suggestMapping(sec.rawRows)
    return SheetDraftConfig(
        headerRow1Based = s.headerRow1Based,
        startDataRow1Based = s.startDataRow1Based,
        nameCols = listOf(s.nameCol),
        prefixCol = s.prefixCol,
        quantityCol = s.quantityCol,
        watermarkCols = s.watermarkCols
    )
}

private fun extractColHeaders(rawRows: List<List<String>>, headerRow1Based: Int): List<String> {
    val colCount = rawRows.maxOfOrNull { it.size }?.coerceAtLeast(1) ?: 1
    val headerRow = if (headerRow1Based in 1..rawRows.size) rawRows[headerRow1Based - 1] else emptyList()
    return (0 until colCount).map { idx ->
        headerRow.getOrElse(idx) { "" }.trim().ifEmpty { "第${idx + 1}列" }
    }
}

@Composable
private fun SheetSelectionPage(
    bundle: ParsedFileBundle,
    selectedSectionIds: Set<String>,
    configuredSectionIds: Set<String>,
    configsBySection: Map<String, SheetDraftConfig>,
    onToggleSelect: (String) -> Unit,
    onSelectAll: () -> Unit,
    onClearAll: () -> Unit,
    onOpenSheetConfig: (String) -> Unit,
    onConfirmImport: () -> Unit,
    onDismiss: () -> Unit
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.Close, contentDescription = "关闭导入")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "选择要导入的工作表",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${bundle.fileName} · 共 ${bundle.sections.size} 张工作表",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
            }
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp
            ) {
                Column {
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier.weight(0.65f)
                        ) {
                            Text("取消")
                        }
                        Button(
                            onClick = onConfirmImport,
                            enabled = selectedSectionIds.isNotEmpty(),
                            modifier = Modifier.weight(1.35f)
                        ) {
                            Text(
                                text = if (selectedSectionIds.isEmpty()) {
                                    "请先勾选工作表"
                                } else {
                                    "确认导入 (${selectedSectionIds.size} 张表)"
                                },
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // 顶部快捷操作栏：已勾选统计 + 全选 / 清空
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "已勾选 ${selectedSectionIds.size} / ${bundle.sections.size} 张工作表",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = if (selectedSectionIds.isNotEmpty()) Color(0xFF6FE88A) else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = onSelectAll) {
                        Text("全选", fontSize = 13.sp)
                    }
                    TextButton(onClick = onClearAll) {
                        Text("清空", fontSize = 13.sp)
                    }
                }
            }

            Text(
                text = "左侧复选框自由勾选要导入的 Sheet；点击工作表名称自动进入表头、起始行与显示列设置。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(bundle.sections, key = { it.id }) { sec ->
                    val checked = sec.id in selectedSectionIds
                    val configured = sec.id in configuredSectionIds
                    val cfg = configsBySection[sec.id] ?: defaultDraftConfig(sec)
                    val colHeaders = remember(sec, cfg.headerRow1Based) {
                        extractColHeaders(sec.rawRows, cfg.headerRow1Based)
                    }
                    val headerDesc = if (cfg.headerRow1Based == 0) "无表头" else "表头第${cfg.headerRow1Based}行"
                    val startDesc = "首条第${cfg.startDataRow1Based}行"
                    val effectiveWmCols = cfg.watermarkCols.ifEmpty { cfg.nameCols.ifEmpty { listOf(0) } }
                    val wmNames = effectiveWmCols.mapNotNull { colHeaders.getOrNull(it) }
                    val wmSummary = when {
                        wmNames.isEmpty() -> "自动"
                        wmNames.size <= 3 -> wmNames.joinToString("、")
                        else -> wmNames.take(3).joinToString("、") + " 等${wmNames.size}列"
                    }
                    val qtySuffix = if (cfg.quantityCol in colHeaders.indices) {
                        " · 连拍：${colHeaders[cfg.quantityCol]}"
                    } else {
                        ""
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(
                                if (checked) Color(0xFF00B42A).copy(alpha = 0.09f)
                                else MaterialTheme.colorScheme.surface
                            )
                            .border(
                                width = if (checked) 1.2.dp else 0.8.dp,
                                color = if (checked) Color(0xFF00B42A).copy(alpha = 0.45f)
                                else Color.White.copy(alpha = 0.1f),
                                shape = RoundedCornerShape(14.dp)
                            ),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // 左侧独立勾选区域：只切换勾选，不跳转
                        Box(
                            modifier = Modifier
                                .clickable { onToggleSelect(sec.id) }
                                .padding(start = 12.dp, end = 6.dp, top = 16.dp, bottom = 16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = if (checked) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                                contentDescription = if (checked) "取消导入此表" else "勾选导入此表",
                                tint = if (checked) Color(0xFF00B42A) else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(24.dp)
                            )
                        }

                        // 右侧主体区域：点击立即跳转进入该 Sheet 的行列设置页
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onOpenSheetConfig(sec.id) }
                                .padding(start = 6.dp, end = 12.dp, top = 12.dp, bottom = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = sec.title,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    val (badgeText, badgeBg, badgeFg) = when {
                                        configured && checked -> Triple(
                                            "已配置",
                                            Color(0xFF00B42A).copy(alpha = 0.22f),
                                            Color(0xFF7FE69A)
                                        )
                                        checked -> Triple(
                                            "默认识别",
                                            MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                                            Color(0xFF8CC0FF)
                                        )
                                        else -> Triple(
                                            "不导入",
                                            Color.White.copy(alpha = 0.08f),
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = badgeBg
                                    ) {
                                        Text(
                                            text = badgeText,
                                            fontSize = 10.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = badgeFg,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }

                                Text(
                                    text = "共 ${sec.rawRows.size} 行 · $headerDesc · $startDesc",
                                    fontSize = 12.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )

                                Text(
                                    text = "水印：$wmSummary$qtySuffix",
                                    fontSize = 11.5.sp,
                                    color = if (checked) Color(0xFF8CC0FF) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }

                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = "进入此表配置",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(22.dp)
                                )
                                Text(
                                    text = "设置",
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SheetConfigPage(
    bundle: ParsedFileBundle,
    section: ParsedTableSection,
    sectionIndex: Int,
    hasMultipleSheets: Boolean,
    isCurrentChecked: Boolean,
    selectedCount: Int,
    config: SheetDraftConfig,
    nextUnconfiguredChecked: ParsedTableSection?,
    syncedBannerText: String?,
    onUpdateConfig: ((SheetDraftConfig) -> SheetDraftConfig) -> Unit,
    onToggleCurrentChecked: () -> Unit,
    onSyncToOtherSelected: () -> Unit,
    onCheckAndReturnToList: () -> Unit,
    onGoToNextSheet: (String) -> Unit,
    onBackToSheetList: () -> Unit,
    onConfirmImport: () -> Unit,
    onDismiss: () -> Unit
) {
    val rawRows = section.rawRows
    val colCount = rawRows.maxOfOrNull { it.size }?.coerceAtLeast(1) ?: 1

    val headerRow1Based = config.headerRow1Based
    val startDataRow1Based = config.startDataRow1Based
    val nameCols = config.nameCols
    val prefixCol = config.prefixCol
    val quantityCol = config.quantityCol
    val watermarkCols = config.watermarkCols

    val scrollState = rememberScrollState()
    var startRowInput by remember(section.id) { mutableStateOf(startDataRow1Based.toString()) }
    var rowPickTarget by remember(section.id) { mutableStateOf(RowPickTarget.HEADER) }
    var visiblePreviewRows by remember(section.id) { mutableIntStateOf(10) }

    LaunchedEffect(section.id) {
        scrollState.scrollTo(0)
    }

    LaunchedEffect(section.id, startDataRow1Based) {
        if (startRowInput != startDataRow1Based.toString()) {
            startRowInput = startDataRow1Based.toString()
        }
    }

    val colHeaders = remember(rawRows, headerRow1Based, colCount) {
        extractColHeaders(rawRows, headerRow1Based)
    }

    val colLabels = remember(colHeaders) {
        colHeaders.mapIndexed { idx, h ->
            if (h == "第${idx + 1}列") h else "${idx + 1}.$h"
        }
    }

    val sampleDataRow = remember(rawRows, startDataRow1Based) {
        val fromIdx = (startDataRow1Based - 1).coerceIn(0, (rawRows.size - 1).coerceAtLeast(0))
        rawRows.drop(fromIdx).firstOrNull { row -> row.any { it.isNotBlank() } } ?: emptyList()
    }
    val sampleItem = remember(sampleDataRow, startDataRow1Based) {
        InventoryItem(
            id = "preview_sample",
            rowIndex = startDataRow1Based,
            originalColumns = sampleDataRow
        )
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .statusBarsPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            if (hasMultipleSheets) onBackToSheetList() else onDismiss()
                        }
                    ) {
                        Icon(
                            imageVector = if (hasMultipleSheets) {
                                Icons.AutoMirrored.Rounded.ArrowBack
                            } else {
                                Icons.Rounded.Close
                            },
                            contentDescription = if (hasMultipleSheets) "返回工作表列表" else "取消导入"
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (hasMultipleSheets) section.title else "导入盘点表配置",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (hasMultipleSheets) {
                                "工作表 ${sectionIndex + 1}/${bundle.sections.size} · 共 ${rawRows.size} 行"
                            } else {
                                "${bundle.fileName} · 共 ${rawRows.size} 行"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (hasMultipleSheets) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (isCurrentChecked) {
                                Color(0xFF00B42A).copy(alpha = 0.18f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            modifier = Modifier
                                .padding(end = 6.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(
                                    width = 1.dp,
                                    color = if (isCurrentChecked) Color(0xFF00B42A).copy(alpha = 0.6f)
                                    else Color.White.copy(alpha = 0.12f),
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable { onToggleCurrentChecked() }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = if (isCurrentChecked) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                                    contentDescription = null,
                                    tint = if (isCurrentChecked) Color(0xFF6FE88A) else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (isCurrentChecked) "导入此表" else "未勾选",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isCurrentChecked) Color(0xFF6FE88A) else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
            }
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 4.dp
            ) {
                Column {
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!hasMultipleSheets) {
                            OutlinedButton(
                                onClick = onDismiss,
                                modifier = Modifier.weight(0.65f)
                            ) {
                                Text("取消")
                            }
                            Button(
                                onClick = onConfirmImport,
                                modifier = Modifier.weight(1.35f)
                            ) {
                                Text("确认导入", fontWeight = FontWeight.Bold)
                            }
                        } else {
                            OutlinedButton(
                                onClick = onBackToSheetList,
                                modifier = Modifier.weight(0.8f)
                            ) {
                                Text("返回表列表", maxLines = 1)
                            }
                            when {
                                !isCurrentChecked -> {
                                    Button(
                                        onClick = onCheckAndReturnToList,
                                        modifier = Modifier.weight(1.35f)
                                    ) {
                                        Text(
                                            text = "勾选并完成设置",
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                    }
                                }
                                nextUnconfiguredChecked != null -> {
                                    Button(
                                        onClick = { onGoToNextSheet(nextUnconfiguredChecked.id) },
                                        modifier = Modifier.weight(1.35f)
                                    ) {
                                        Text(
                                            text = "下一张：${nextUnconfiguredChecked.title}",
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                                else -> {
                                    Button(
                                        onClick = onConfirmImport,
                                        enabled = selectedCount > 0,
                                        modifier = Modifier.weight(1.35f)
                                    ) {
                                        Text(
                                            text = "确认导入 ($selectedCount 张表)",
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(scrollState)
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. 直接点击预览行来选中「表头行」和「首条数据行」
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "1. 选择表头行与首条数据行（共 ${rawRows.size} 行）",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = headerRow1Based == 0,
                        onClick = {
                            if (headerRow1Based == 0) {
                                onUpdateConfig { it.copy(headerRow1Based = 1) }
                                rowPickTarget = RowPickTarget.HEADER
                            } else {
                                onUpdateConfig { it.copy(headerRow1Based = 0) }
                                rowPickTarget = RowPickTarget.START_DATA
                            }
                        },
                        label = { Text("无表头", fontSize = 11.5.sp) }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val headerActive = rowPickTarget == RowPickTarget.HEADER
                    val headerColor = Color(0xFF4080FF)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (headerActive) headerColor.copy(alpha = 0.24f)
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                            )
                            .border(
                                width = if (headerActive) 1.5.dp else 1.dp,
                                color = if (headerActive) headerColor else Color.White.copy(alpha = 0.1f),
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable { rowPickTarget = RowPickTarget.HEADER }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "点下方选表头行",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (headerActive) Color(0xFF8CC0FF) else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (headerRow1Based == 0) "当前：无表头" else "当前：第 $headerRow1Based 行",
                            fontSize = 11.5.sp,
                            color = if (headerActive) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    val startActive = rowPickTarget == RowPickTarget.START_DATA
                    val startColor = Color(0xFF00B42A)
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (startActive) startColor.copy(alpha = 0.22f)
                                else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                            )
                            .border(
                                width = if (startActive) 1.5.dp else 1.dp,
                                color = if (startActive) startColor else Color.White.copy(alpha = 0.1f),
                                shape = RoundedCornerShape(10.dp)
                            )
                            .clickable { rowPickTarget = RowPickTarget.START_DATA }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "点下方选首条数据",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (startActive) Color(0xFF7FE69A) else MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "当前：第 $startDataRow1Based 行",
                            fontSize = 11.5.sp,
                            color = if (startActive) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text(
                    text = if (rowPickTarget == RowPickTarget.HEADER) {
                        "👇 直接点击下方「表头」那一行（选完自动切到选首条数据）"
                    } else {
                        "👇 直接点击下方「第一条数据」那一行"
                    },
                    fontSize = 12.sp,
                    color = if (rowPickTarget == RowPickTarget.HEADER) Color(0xFF7EB0FF) else Color(0xFF6FE88A)
                )

                val previewLines = rawRows.take(visiblePreviewRows)
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    previewLines.forEachIndexed { idx, row ->
                        val rowNum = idx + 1
                        val isHeader = rowNum == headerRow1Based
                        val isStart = rowNum == startDataRow1Based
                        val rowBg = when {
                            isHeader -> Color(0xFF165DFF).copy(alpha = 0.28f)
                            isStart -> Color(0xFF00B42A).copy(alpha = 0.24f)
                            rowNum < startDataRow1Based -> Color.Black.copy(alpha = 0.25f)
                            else -> MaterialTheme.colorScheme.surface
                        }
                        val borderColor = when {
                            isHeader -> Color(0xFF4080FF)
                            isStart -> Color(0xFF00B42A)
                            else -> Color.White.copy(alpha = 0.08f)
                        }
                        val badge = when {
                            isHeader -> "表头"
                            isStart -> "首条数据"
                            rowNum < startDataRow1Based -> "跳过"
                            else -> ""
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(rowBg)
                                .border(
                                    width = if (isHeader || isStart) 1.3.dp else 0.6.dp,
                                    color = borderColor,
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .clickable {
                                    if (rowPickTarget == RowPickTarget.HEADER) {
                                        onUpdateConfig { cur ->
                                            val nextStart = if (cur.startDataRow1Based <= rowNum && rowNum < rawRows.size) {
                                                rowNum + 1
                                            } else {
                                                cur.startDataRow1Based
                                            }
                                            cur.copy(headerRow1Based = rowNum, startDataRow1Based = nextStart)
                                        }
                                        rowPickTarget = RowPickTarget.START_DATA
                                    } else {
                                        onUpdateConfig { cur ->
                                            val nextHeader = if (cur.headerRow1Based == rowNum) {
                                                (rowNum - 1).coerceAtLeast(0)
                                            } else {
                                                cur.headerRow1Based
                                            }
                                            cur.copy(headerRow1Based = nextHeader, startDataRow1Based = rowNum)
                                        }
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "行$rowNum",
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = when {
                                    isHeader -> Color(0xFF7EB0FF)
                                    isStart -> Color(0xFF6FE88A)
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                            Text(
                                text = row.filter { it.isNotBlank() }.joinToString(" | ").ifBlank { "（空行）" },
                                fontSize = 12.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (badge.isNotEmpty()) {
                                Text(
                                    text = badge,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = when {
                                        isHeader -> Color(0xFF7EB0FF)
                                        isStart -> Color(0xFF6FE88A)
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    }
                }

                if (rawRows.size > visiblePreviewRows) {
                    TextButton(
                        onClick = {
                            visiblePreviewRows = (visiblePreviewRows + 10).coerceAtMost(rawRows.size)
                        }
                    ) {
                        Text("展开更多行（当前前 $visiblePreviewRows / ${rawRows.size} 行）", fontSize = 12.5.sp)
                    }
                }

                if (rawRows.size > 10) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "首条数据行微调：第",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        IconButton(
                            onClick = {
                                onUpdateConfig {
                                    it.copy(startDataRow1Based = (it.startDataRow1Based - 1).coerceAtLeast(1))
                                }
                            },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(Icons.Rounded.Remove, contentDescription = "减一行", modifier = Modifier.size(16.dp))
                        }
                        OutlinedTextField(
                            value = startRowInput,
                            onValueChange = { v ->
                                val clean = v.filter { it.isDigit() }.take(5)
                                startRowInput = clean
                                clean.toIntOrNull()?.let { num ->
                                    onUpdateConfig {
                                        it.copy(startDataRow1Based = num.coerceIn(1, rawRows.size.coerceAtLeast(1)))
                                    }
                                }
                            },
                            modifier = Modifier.width(68.dp),
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                        IconButton(
                            onClick = {
                                onUpdateConfig {
                                    it.copy(
                                        startDataRow1Based = (it.startDataRow1Based + 1)
                                            .coerceAtMost(rawRows.size.coerceAtLeast(1))
                                    )
                                }
                            },
                            modifier = Modifier.size(30.dp)
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "加一行", modifier = Modifier.size(16.dp))
                        }
                        Text(
                            text = "行",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            // 2. 拍照水印显示列（自由多选）
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "2. 拍照水印显示哪些列（可多选）",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = "勾选的列会在拍照时直接印在照片水印上。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    colLabels.forEachIndexed { idx, label ->
                        val selected = idx in watermarkCols
                        FilterChip(
                            selected = selected,
                            onClick = {
                                onUpdateConfig { cur ->
                                    val next = if (selected) {
                                        cur.watermarkCols.filterNot { it == idx }
                                    } else {
                                        (cur.watermarkCols + idx).sorted()
                                    }
                                    cur.copy(watermarkCols = next)
                                }
                            },
                            label = { Text(label, maxLines = 1) }
                        )
                    }
                }

                if (sampleDataRow.isNotEmpty()) {
                    val effectiveWmCols = watermarkCols.ifEmpty { nameCols.ifEmpty { listOf(0) } }
                    val wmPreview = sampleItem.watermarkFieldPairs(colHeaders, effectiveWmCols)
                        .joinToString("  ·  ") { "${it.first}：${it.second}" }
                    if (wmPreview.isNotBlank()) {
                        ImportLivePreviewBox(
                            badge = "照片水印效果",
                            previewText = wmPreview,
                            accentColor = Color(0xFF4080FF)
                        )
                    }
                }
            }

            // 3. 盘点列表显示样式（物品名称多选 + 定位列）
            if (colCount > 1) {
                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "3. 盘点列表中怎么显示每一项",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "用于项目清单和拍照切换条里显示物品名称，方便快速找对应物品（不影响照片水印）。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (sampleDataRow.isNotEmpty()) {
                        val listPreview = sampleItem.displayLabel(
                            nameCols = nameCols.ifEmpty { listOf(0) },
                            prefixCol = prefixCol
                        )
                        ImportLivePreviewBox(
                            badge = "列表显示效果",
                            previewText = listPreview,
                            accentColor = Color(0xFF00B42A)
                        )
                    }

                    Text(
                        text = "物品名称列（可多选，例如同时选「物品名称 + 规格型号」）",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        colLabels.forEachIndexed { idx, label ->
                            val selected = idx in nameCols
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    onUpdateConfig { cur ->
                                        val next = if (selected) {
                                            if (cur.nameCols.size > 1) cur.nameCols.filterNot { it == idx } else cur.nameCols
                                        } else {
                                            cur.nameCols + idx
                                        }
                                        cur.copy(nameCols = next)
                                    }
                                },
                                label = { Text(label, maxLines = 1) }
                            )
                        }
                    }

                    Text(
                        text = "定位列（可选，显示在最前面，如序号 / 编号 / 存放位置）",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = prefixCol == -1,
                            onClick = { onUpdateConfig { it.copy(prefixCol = -1) } },
                            label = { Text("不设定位列") }
                        )
                        colLabels.forEachIndexed { idx, label ->
                            FilterChip(
                                selected = prefixCol == idx,
                                onClick = { onUpdateConfig { it.copy(prefixCol = idx) } },
                                label = { Text(label, maxLines = 1) }
                            )
                        }
                    }
                }

                // 4. 多数量自动连拍设置
                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "4. 多数量自动连拍设置（可选）",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "如果表格里有「数量」列，选中后遇到数量大于 1 的物品，拍照会自动默认切到「连拍」（拍几张由你自定，也可随时切回单拍）。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = quantityCol == -1,
                            onClick = { onUpdateConfig { it.copy(quantityCol = -1) } },
                            label = { Text("不启用（默认单拍）") }
                        )
                        colLabels.forEachIndexed { idx, label ->
                            FilterChip(
                                selected = quantityCol == idx,
                                onClick = { onUpdateConfig { it.copy(quantityCol = idx) } },
                                label = { Text(label, maxLines = 1) }
                            )
                        }
                    }

                    val qtyPreviewText = when {
                        quantityCol == -1 -> "已关闭自动连拍：每项默认单拍，拍照时仍可随时手动切「连拍」"
                        sampleDataRow.isEmpty() -> "已绑定「${colHeaders.getOrElse(quantityCol) { "" }}」列，读到数量 > 1 默认切到连拍"
                        else -> {
                            val rawVal = sampleItem.cellAt(quantityCol)
                            val parsedQty = sampleItem.expectedQuantity(quantityCol)
                            when {
                                rawVal.isEmpty() -> "首行该列为空（后续行读到数量 > 1 时默认切到连拍）"
                                parsedQty > 1 -> "首行读到「$rawVal」→ 拍照默认落在「连拍」（不限张数，也可切单拍）"
                                else -> "首行读到「$rawVal」→ 默认单拍（遇到 > 1 的行默认切到连拍）"
                            }
                        }
                    }
                    ImportLivePreviewBox(
                        badge = "连拍识别结果",
                        previewText = qtyPreviewText,
                        accentColor = Color(0xFFFF9A2E)
                    )
                }
            }

            // 同格式多表一键同步卡片
            if (hasMultipleSheets && isCurrentChecked && selectedCount > 1) {
                HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = syncedBannerText ?: "多张工作表格式相同？可将当前行列设置一键套用到其余 ${selectedCount - 1} 张已选表。",
                        fontSize = 12.sp,
                        color = if (syncedBannerText != null) Color(0xFF6FE88A) else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedButton(
                        onClick = onSyncToOtherSelected,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("同步此配置到其余 ${selectedCount - 1} 张已选表")
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun ImportLivePreviewBox(
    badge: String,
    previewText: String,
    accentColor: Color
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(accentColor.copy(alpha = 0.12f))
            .border(1.dp, accentColor.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Text(
            text = badge,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = accentColor
        )
        Text(
            text = previewText,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
