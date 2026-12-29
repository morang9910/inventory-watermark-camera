package com.inventory.watermarkcamera.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.inventory.watermarkcamera.model.InventoryItem
import com.inventory.watermarkcamera.model.InventoryProject
import com.inventory.watermarkcamera.model.InventorySheet
import com.inventory.watermarkcamera.model.InventoryStatus
import com.inventory.watermarkcamera.model.ProjectPhotoRecord
import com.inventory.watermarkcamera.model.SpecialPhotoType
import com.inventory.watermarkcamera.model.SurplusRecord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class DetailItemFilter(val label: String) {
    UNCOUNTED("待盘"),
    COUNTED("已盘"),
    MISSING("盘亏"),
    SURPLUS("盘盈"),
    ALL("全部")
}

private enum class PhotoGalleryFilter(val label: String) {
    ALL("全部"),
    CURRENT_SHEET("当前表"),
    SURPLUS("盘盈"),
    SPECIAL("合影/其他")
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProjectDetailScreen(
    projectId: String,
    viewModel: WatermarkViewModel
) {
    val context = LocalContext.current
    val projects by viewModel.projects.collectAsState()
    val activeSheetState by viewModel.activeSheet.collectAsState()
    val isParsingFile by viewModel.isParsingFile.collectAsState()
    val exportProgressText by viewModel.exportProgressText.collectAsState()

    val project = projects.find { it.id == projectId }
    if (project == null) {
        LaunchedEffect(Unit) { viewModel.goToProjectList() }
        return
    }

    val currentSheet = activeSheetState?.takeIf { s -> project.sheets.any { it.id == s.id } }
        ?: project.sheets.firstOrNull()

    var selectedTab by remember { mutableIntStateOf(0) } // 0=盘点内容, 1=盘点照片
    var searchQuery by remember { mutableStateOf("") }
    var itemFilter by remember { mutableStateOf(DetailItemFilter.UNCOUNTED) }
    var photoFilter by remember { mutableStateOf(PhotoGalleryFilter.ALL) }
    var showExportMenu by remember { mutableStateOf(false) }
    var showSpecialMenu by remember { mutableStateOf(false) }
    var specialInputType by remember { mutableStateOf<SpecialPhotoType?>(null) }
    var showWatermarkColsDialog by remember { mutableStateOf(false) }
    var sheetToDelete by remember { mutableStateOf<InventorySheet?>(null) }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.parseInventoryFileForProject(project.id, uri)
        }
    }

    val launchImport: () -> Unit = {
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

    val shareExportFile: (File, String, String) -> Unit = { file, mimeType, chooserTitle ->
        val contentUri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, contentUri)
            putExtra(Intent.EXTRA_SUBJECT, file.name)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            context.startActivity(Intent.createChooser(shareIntent, chooserTitle))
        } catch (_: Exception) {
            Toast.makeText(context, "已生成：${file.name}", Toast.LENGTH_LONG).show()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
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
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = { viewModel.goToProjectList() }) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回项目列表")
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = project.name,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "已盘 ${project.countedItems}/${project.totalItems} · 在库 ${project.inStockItems} · 盘亏 ${project.missingItems} · 盘盈 ${project.surplusItems} · ${project.photoCount}张照",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = launchImport) {
                            Icon(
                                imageVector = Icons.Rounded.UploadFile,
                                contentDescription = "导入表格",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Box {
                            IconButton(
                                onClick = { showExportMenu = true },
                                enabled = project.sheets.isNotEmpty() || project.photos.isNotEmpty()
                            ) {
                                Icon(Icons.Rounded.IosShare, contentDescription = "导出结果")
                            }
                            DropdownMenu(
                                expanded = showExportMenu,
                                onDismissRequest = { showExportMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = "📦 打包导出（表格 + ${project.photoCount}张照片 ZIP）",
                                            fontWeight = FontWeight.Bold
                                        )
                                    },
                                    onClick = {
                                        showExportMenu = false
                                        viewModel.exportProjectZip(project.id) { res ->
                                            shareExportFile(res.zipFile, "application/zip", "分享盘点打包文件（表格+照片）")
                                        }
                                    }
                                )
                                if (currentSheet != null) {
                                    DropdownMenuItem(
                                        text = { Text("仅导出当前表「${currentSheet.name}」CSV") },
                                        onClick = {
                                            showExportMenu = false
                                            viewModel.exportCurrentSheetCsv(project.id, currentSheet.id) { f ->
                                                shareExportFile(f, "text/csv", "导出盘点结果表")
                                            }
                                        }
                                    )
                                }
                                if (project.sheets.isNotEmpty()) {
                                    DropdownMenuItem(
                                        text = { Text("仅导出项目汇总 CSV（全部表）") },
                                        onClick = {
                                            showExportMenu = false
                                            viewModel.exportProjectMergedCsv(project.id) { f ->
                                                shareExportFile(f, "text/csv", "导出项目汇总表")
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }

                    if (project.totalItems > 0) {
                        LinearProgressIndicator(
                            progress = { project.countedItems.toFloat() / project.totalItems.toFloat() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(3.dp)
                        )
                    }

                    // Sheet / 子表切换栏
                    if (project.sheets.isNotEmpty()) {
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            items(project.sheets, key = { it.id }) { sheet ->
                                val selected = sheet.id == currentSheet?.id
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.clickable { viewModel.selectSheet(sheet.id) }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Text(
                                            text = sheet.name,
                                            color = Color.White,
                                            fontSize = 12.5.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                            maxLines = 1
                                        )
                                        Text(
                                            text = "${sheet.countedCount}/${sheet.totalCount}",
                                            color = Color.White.copy(alpha = 0.8f),
                                            fontSize = 11.sp
                                        )
                                    }
                                }
                            }
                        }
                    }

                    TabRow(
                        selectedTabIndex = selectedTab,
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        Tab(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            text = { Text("盘点内容 (${currentSheet?.totalCount ?: 0})") }
                        )
                        Tab(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            text = { Text("盘点照片 (${project.photoCount})") }
                        )
                    }
                }
            },
            bottomBar = {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 4.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(0.95f)) {
                            OutlinedButton(
                                onClick = { showSpecialMenu = true },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Rounded.AddCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("盘盈/合影", maxLines = 1)
                            }
                            DropdownMenu(
                                expanded = showSpecialMenu,
                                onDismissRequest = { showSpecialMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("🟣 登记表外盘盈（拍照）", fontWeight = FontWeight.SemiBold) },
                                    onClick = {
                                        showSpecialMenu = false
                                        specialInputType = SpecialPhotoType.SURPLUS_ITEM
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("👥 拍盘点合影") },
                                    onClick = {
                                        showSpecialMenu = false
                                        viewModel.openProjectSpecialCamera(project.id, SpecialPhotoType.GROUP_PHOTO)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("🏢 拍环境全景") },
                                    onClick = {
                                        showSpecialMenu = false
                                        viewModel.openProjectSpecialCamera(project.id, SpecialPhotoType.ENVIRONMENT)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("✍️ 拍签字单据") },
                                    onClick = {
                                        showSpecialMenu = false
                                        viewModel.openProjectSpecialCamera(project.id, SpecialPhotoType.SIGN_SHEET)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("📌 拍其他照片（自定义）") },
                                    onClick = {
                                        showSpecialMenu = false
                                        specialInputType = SpecialPhotoType.OTHER
                                    }
                                )
                            }
                        }
                        Button(
                            onClick = {
                                viewModel.openProjectCamera(
                                    projectId = project.id,
                                    sheetId = currentSheet?.id
                                )
                            },
                            modifier = Modifier.weight(1.25f)
                        ) {
                            Icon(Icons.Rounded.CameraAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("开始盘点拍照", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        ) { innerPadding ->
            if (selectedTab == 0) {
                InventoryItemsTab(
                    project = project,
                    currentSheet = currentSheet,
                    searchQuery = searchQuery,
                    onSearchChange = { searchQuery = it },
                    filter = itemFilter,
                    onFilterChange = { itemFilter = it },
                    onImportClick = launchImport,
                    onConfigureWatermarkCols = { showWatermarkColsDialog = true },
                    onDeleteSheet = { sheetToDelete = it },
                    onShootItem = { sheet, item ->
                        viewModel.openProjectCamera(project.id, sheet.id, item.id)
                    },
                    onResetItem = { sheet, item ->
                        viewModel.resetItemCounted(project.id, sheet.id, item.id)
                    },
                    onDeleteSurplus = { recId ->
                        viewModel.deleteSurplusRecord(project.id, recId)
                    },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                )
            } else {
                ProjectPhotosTab(
                    project = project,
                    currentSheet = currentSheet,
                    filter = photoFilter,
                    onFilterChange = { photoFilter = it },
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                )
            }
        }

        if (isParsingFile || exportProgressText != null) {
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
                        Text(exportProgressText ?: "正在解析盘点表（Excel / CSV）…")
                    }
                }
            }
        }
    }

    if (showWatermarkColsDialog && currentSheet != null) {
        var selectedCols by remember(currentSheet.id, currentSheet.watermarkCols) {
            mutableStateOf(currentSheet.watermarkCols)
        }
        var selectedQtyCol by remember(currentSheet.id, currentSheet.quantityCol) {
            mutableIntStateOf(currentSheet.quantityCol)
        }
        AlertDialog(
            onDismissRequest = { showWatermarkColsDialog = false },
            title = { Text("列设置 · ${currentSheet.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "拍照水印显示列（自由多选，无需重导表格）：",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        currentSheet.headers.forEachIndexed { idx, header ->
                            val checked = idx in selectedCols
                            FilterChip(
                                selected = checked,
                                onClick = {
                                    selectedCols = if (checked) {
                                        selectedCols.filterNot { it == idx }
                                    } else {
                                        (selectedCols + idx).sorted()
                                    }
                                },
                                label = { Text(header) }
                            )
                        }
                    }

                    Text(
                        text = "多数量自动连拍列（可选，数量 > 1 自动连拍）：",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        FilterChip(
                            selected = selectedQtyCol == -1,
                            onClick = { selectedQtyCol = -1 },
                            label = { Text("不启用") }
                        )
                        currentSheet.headers.forEachIndexed { idx, header ->
                            FilterChip(
                                selected = selectedQtyCol == idx,
                                onClick = { selectedQtyCol = idx },
                                label = { Text(header) }
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.updateSheetColumnsConfig(
                            projectId = project.id,
                            sheetId = currentSheet.id,
                            watermarkCols = selectedCols,
                            quantityCol = selectedQtyCol
                        )
                        showWatermarkColsDialog = false
                    },
                    enabled = selectedCols.isNotEmpty()
                ) {
                    Text("保存")
                }
            },
            dismissButton = {
                TextButton(onClick = { showWatermarkColsDialog = false }) {
                    Text("取消")
                }
            }
        )
    }

    sheetToDelete?.let { sheet ->
        AlertDialog(
            onDismissRequest = { sheetToDelete = null },
            title = { Text("移除工作表？") },
            text = { Text("确认从当前项目中移除「${sheet.name}」？已拍摄的照片仍会保留在「盘点照片」和系统相册中。") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.deleteSheetFromProject(project.id, sheet.id)
                        sheetToDelete = null
                    }
                ) {
                    Text("移除")
                }
            },
            dismissButton = {
                TextButton(onClick = { sheetToDelete = null }) {
                    Text("取消")
                }
            }
        )
    }

    specialInputType?.let { type ->
        SpecialPhotoInputDialog(
            type = type,
            onConfirm = { label, qty ->
                specialInputType = null
                viewModel.openProjectSpecialCamera(
                    projectId = project.id,
                    specialType = type,
                    label = label,
                    surplusQuantity = qty
                )
            },
            onDismiss = { specialInputType = null }
        )
    }
}

@Composable
internal fun SpecialPhotoInputDialog(
    type: SpecialPhotoType,
    initialLabel: String = "",
    initialQuantity: String = "1",
    confirmText: String = "进入拍照",
    titleOverride: String? = null,
    onConfirm: (label: String, quantity: String) -> Unit,
    onDismiss: () -> Unit
) {
    var label by remember(type, initialLabel) { mutableStateOf(initialLabel) }
    var quantity by remember(type, initialQuantity) { mutableStateOf(initialQuantity.ifBlank { "1" }) }
    val isSurplus = type == SpecialPhotoType.SURPLUS_ITEM

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = titleOverride ?: if (isSurplus) "登记表外盘盈物品" else "拍摄其他专项照片",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(if (isSurplus) "盘盈物品名称" else "照片主题/名称") },
                    placeholder = { Text(if (isSurplus) "例如：多余戴尔显示器" else "例如：3号仓库门牌 / 封条留证") }
                )
                if (isSurplus) {
                    OutlinedTextField(
                        value = quantity,
                        onValueChange = { quantity = it.take(10) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("盘盈数量") },
                        placeholder = { Text("例如：1 或 2台") }
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(label, quantity) },
                enabled = label.isNotBlank() || !isSurplus
            ) {
                Text(confirmText)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("取消")
            }
        }
    )
}

@Composable
private fun InventoryItemsTab(
    project: InventoryProject,
    currentSheet: InventorySheet?,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    filter: DetailItemFilter,
    onFilterChange: (DetailItemFilter) -> Unit,
    onImportClick: () -> Unit,
    onConfigureWatermarkCols: () -> Unit,
    onDeleteSheet: (InventorySheet) -> Unit,
    onShootItem: (InventorySheet, InventoryItem) -> Unit,
    onResetItem: (InventorySheet, InventoryItem) -> Unit,
    onDeleteSurplus: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    if (currentSheet == null) {
        if (project.surplusRecords.isNotEmpty()) {
            Column(
                modifier = modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "尚未导入盘点表，可随时导入 Excel / CSV",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onImportClick) {
                        Text("导入盘点表")
                    }
                }
                Text(
                    text = "表外盘盈记录（${project.surplusRecords.size}条）",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(InventoryStatus.SURPLUS.colorArgb)
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(project.surplusRecords, key = { "surplus_${it.id}" }) { rec ->
                        SurplusRecordCard(
                            record = rec,
                            onDelete = { onDeleteSurplus(rec.id) }
                        )
                    }
                }
            }
            return
        }
        Box(
            modifier = modifier.padding(28.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.UploadFile,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(52.dp)
                )
                Text(
                    text = "项目「${project.name}」还没有盘点表",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "支持导入多 Sheet 的 Excel（.xlsx）或 CSV 盘点表；也可直接点击底部「盘盈/合影」拍摄专项照片。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(onClick = onImportClick) {
                    Text("立即导入盘点表")
                }
            }
        }
        return
    }

    Column(
        modifier = modifier.padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Spacer(Modifier.height(2.dp))
        // 当前表水印列信息 + 快速调整入口
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val colNames = currentSheet.watermarkCols.mapNotNull { idx ->
                currentSheet.headers.getOrNull(idx)
            }.joinToString(" / ")
            Text(
                text = "水印显示列：$colNames",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = onConfigureWatermarkCols,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(3.dp))
                    Text("改列", fontSize = 12.sp)
                }
                IconButton(
                    onClick = { onDeleteSheet(currentSheet) },
                    modifier = Modifier.size(28.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = "移除此工作表",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(17.dp)
                    )
                }
            }
        }

        // 搜索栏
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchChange,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text("搜索物品名称、序号、编号或任意列…") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(Icons.Rounded.Close, contentDescription = "清空")
                    }
                }
            }
        )

        // 状态筛选条
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            items(DetailItemFilter.entries) { f ->
                val count = when (f) {
                    DetailItemFilter.UNCOUNTED -> currentSheet.uncountedCount
                    DetailItemFilter.COUNTED -> currentSheet.countedCount
                    DetailItemFilter.MISSING -> currentSheet.missingCount
                    DetailItemFilter.SURPLUS -> currentSheet.surplusCount + project.surplusRecords.size
                    DetailItemFilter.ALL -> currentSheet.totalCount + project.surplusRecords.size
                }
                FilterChip(
                    selected = filter == f,
                    onClick = { onFilterChange(f) },
                    label = { Text("${f.label} ($count)") }
                )
            }
        }

        val filtered = remember(currentSheet.items, searchQuery, filter) {
            val q = searchQuery.trim().lowercase()
            currentSheet.items.filter { item ->
                val matchFilter = when (filter) {
                    DetailItemFilter.UNCOUNTED -> !item.counted
                    DetailItemFilter.COUNTED -> item.counted
                    DetailItemFilter.MISSING -> item.counted && item.status == InventoryStatus.MISSING
                    DetailItemFilter.SURPLUS -> item.counted && item.status == InventoryStatus.SURPLUS
                    DetailItemFilter.ALL -> true
                }
                val matchQuery = q.isEmpty() || item.originalColumns.any { it.lowercase().contains(q) }
                matchFilter && matchQuery
            }
        }

        val showSurplusList = (filter == DetailItemFilter.SURPLUS || filter == DetailItemFilter.ALL) &&
            project.surplusRecords.isNotEmpty()
        val filteredSurplus = remember(project.surplusRecords, searchQuery, showSurplusList) {
            if (!showSurplusList) emptyList()
            else {
                val q = searchQuery.trim().lowercase()
                project.surplusRecords.filter { rec ->
                    q.isEmpty() || rec.itemName.lowercase().contains(q) || rec.remark.lowercase().contains(q)
                }
            }
        }

        if (filtered.isEmpty() && filteredSurplus.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (searchQuery.isNotBlank()) "未找到匹配「$searchQuery」的条目" else "该分类下暂无条目",
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filtered, key = { it.id }) { item ->
                    DetailItemCard(
                        sheet = currentSheet,
                        item = item,
                        onClick = { onShootItem(currentSheet, item) },
                        onReset = { onResetItem(currentSheet, item) }
                    )
                }
                if (filteredSurplus.isNotEmpty()) {
                    item {
                        Text(
                            text = "表外盘盈记录（${filteredSurplus.size}条）",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(InventoryStatus.SURPLUS.colorArgb),
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                    items(filteredSurplus, key = { "surplus_${it.id}" }) { rec ->
                        SurplusRecordCard(
                            record = rec,
                            onDelete = { onDeleteSurplus(rec.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailItemCard(
    sheet: InventorySheet,
    item: InventoryItem,
    onClick: () -> Unit,
    onReset: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = if (item.counted) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (item.counted) {
                Color(item.status?.colorArgb ?: 0xFF00B42AL)
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.size(22.dp)
        )

        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = item.displayLabel(sheet),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            val fieldsLine = item.watermarkFieldPairs(sheet.headers, sheet.watermarkCols)
                .joinToString(" · ") { "${it.first}:${it.second}" }
            if (fieldsLine.isNotBlank()) {
                Text(
                    text = fieldsLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            val targetQty = item.expectedQuantity(sheet.quantityCol)
            val takenCount = item.photoFileNames.size
            val infoParts = buildList {
                if (takenCount > 0) {
                    add("已拍 $takenCount 张")
                } else if (item.isEffectivelyCounted) {
                    add("已拍 0 张")
                }
                if (targetQty > 1) {
                    add("表内数量 $targetQty")
                }
                if (item.isEffectivelyCounted && item.countedRemark.isNotBlank()) {
                    add("备注：${item.countedRemark}")
                }
            }
            if (infoParts.isNotEmpty()) {
                Text(
                    text = infoParts.joinToString(" · "),
                    fontSize = 11.sp,
                    color = if (targetQty > 1 && !item.counted) {
                        Color(0xFFFFB259)
                    } else {
                        Color(0xFF7EB0FF)
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (item.counted && item.status != null) {
            Surface(
                shape = RoundedCornerShape(8.dp),
                color = Color(item.status.colorArgb).copy(alpha = 0.2f)
            ) {
                Text(
                    text = item.status.label,
                    color = Color(item.status.colorArgb),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
            IconButton(onClick = onReset, modifier = Modifier.size(28.dp)) {
                Icon(
                    imageVector = Icons.Rounded.RestartAlt,
                    contentDescription = "重置待盘",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        } else {
            Icon(
                imageVector = Icons.Rounded.CameraAlt,
                contentDescription = "拍照盘点",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun SurplusRecordCard(
    record: SurplusRecord,
    onDelete: () -> Unit
) {
    val accent = Color(InventoryStatus.SURPLUS.colorArgb)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.CheckCircle,
            contentDescription = null,
            tint = accent,
            modifier = Modifier.size(22.dp)
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = "${record.itemName}（数量：${record.quantity}）",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val sub = buildList {
                if (record.photoFileNames.isNotEmpty()) add("已拍 ${record.photoFileNames.size} 张")
                if (record.remark.isNotBlank()) add("备注：${record.remark}")
            }.joinToString(" · ")
            if (sub.isNotEmpty()) {
                Text(
                    text = sub,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = accent.copy(alpha = 0.2f)
        ) {
            Text(
                text = "表外盘盈",
                color = accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
        IconButton(onClick = onDelete, modifier = Modifier.size(28.dp)) {
            Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = "删除盘盈记录",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun ProjectPhotosTab(
    project: InventoryProject,
    currentSheet: InventorySheet?,
    filter: PhotoGalleryFilter,
    onFilterChange: (PhotoGalleryFilter) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val photos = remember(project.photos, currentSheet?.id, filter) {
        when (filter) {
            PhotoGalleryFilter.ALL -> project.photos
            PhotoGalleryFilter.CURRENT_SHEET -> if (currentSheet != null) {
                project.photos.filter { it.sheetId == currentSheet.id }
            } else {
                project.photos
            }
            PhotoGalleryFilter.SURPLUS -> project.photos.filter {
                it.status == InventoryStatus.SURPLUS || it.specialType == SpecialPhotoType.SURPLUS_ITEM
            }
            PhotoGalleryFilter.SPECIAL -> project.photos.filter {
                it.specialType != null && it.specialType != SpecialPhotoType.SURPLUS_ITEM
            }
        }
    }

    Column(modifier = modifier.padding(horizontal = 12.dp)) {
        LazyRow(
            modifier = Modifier.padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            items(PhotoGalleryFilter.entries) { f ->
                if (f == PhotoGalleryFilter.CURRENT_SHEET && currentSheet == null) return@items
                val count = when (f) {
                    PhotoGalleryFilter.ALL -> project.photos.size
                    PhotoGalleryFilter.CURRENT_SHEET -> project.photos.count { it.sheetId == currentSheet?.id }
                    PhotoGalleryFilter.SURPLUS -> project.photos.count {
                        it.status == InventoryStatus.SURPLUS || it.specialType == SpecialPhotoType.SURPLUS_ITEM
                    }
                    PhotoGalleryFilter.SPECIAL -> project.specialPhotoCount
                }
                FilterChip(
                    selected = filter == f,
                    onClick = { onFilterChange(f) },
                    label = { Text("${f.label} ($count)") }
                )
            }
        }

        if (photos.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PhotoLibrary,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(44.dp)
                    )
                    Text(
                        text = "该项目还没有盘点照片",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "点击下方「开始盘点拍照」后，照片会自动归档到这里",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentPadding = PaddingValues(bottom = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(photos, key = { it.id }) { record ->
                    ProjectPhotoGridCard(
                        record = record,
                        onOpen = {
                            openPhotoInGallery(context, record)
                        },
                        onShare = {
                            sharePhoto(context, record)
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun ProjectPhotoGridCard(
    record: ProjectPhotoRecord,
    onOpen: () -> Unit,
    onShare: () -> Unit
) {
    val context = LocalContext.current
    var bitmap by remember(record.uriString) { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(record.uriString) {
        bitmap = withContext(Dispatchers.IO) {
            loadGridThumb(context, record.uriString)
        }
    }

    val timeStr = remember(record.timestampMillis) {
        SimpleDateFormat("MM-dd HH:mm", Locale.CHINA).format(Date(record.timestampMillis))
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surface)
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(12.dp))
            .clickable(onClick = onOpen)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .background(Color(0xFF1A202B)),
            contentAlignment = Alignment.Center
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap!!.asImageBitmap(),
                    contentDescription = record.itemLabel,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.PhotoLibrary,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.35f),
                    modifier = Modifier.size(32.dp)
                )
            }

            val badgeText = when {
                record.specialType != null -> record.specialType.label
                record.status != null -> record.status.label
                else -> null
            }
            val badgeColor = when {
                record.specialType == SpecialPhotoType.SURPLUS_ITEM -> Color(InventoryStatus.SURPLUS.colorArgb)
                record.specialType != null -> Color(0xFF0EA5E9)
                record.status != null -> Color(record.status.colorArgb)
                else -> Color.Gray
            }
            badgeText?.let { text ->
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = badgeColor.copy(alpha = 0.9f),
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(6.dp)
                ) {
                    Text(
                        text = text,
                        color = Color.White,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }

            IconButton(
                onClick = onShare,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .size(28.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.Black.copy(alpha = 0.45f))
            ) {
                Icon(
                    imageVector = Icons.Rounded.IosShare,
                    contentDescription = "分享照片",
                    tint = Color.White,
                    modifier = Modifier.size(15.dp)
                )
            }
        }

        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = record.itemLabel.ifBlank { record.fileName },
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = listOf(record.sheetName, timeStr).filter { it.isNotBlank() }.joinToString(" · "),
                fontSize = 10.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

private fun openPhotoInGallery(context: Context, record: ProjectPhotoRecord) {
    try {
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(Uri.parse(record.uriString), "image/*")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(intent)
    } catch (_: Exception) {
        Toast.makeText(context, "请在系统相册中查看：${record.fileName}", Toast.LENGTH_SHORT).show()
    }
}

private fun sharePhoto(context: Context, record: ProjectPhotoRecord) {
    try {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/jpeg"
            putExtra(Intent.EXTRA_STREAM, Uri.parse(record.uriString))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "分享盘点水印照片"))
    } catch (_: Exception) {
        Toast.makeText(context, "无法分享此照片", Toast.LENGTH_SHORT).show()
    }
}

private fun loadGridThumb(context: Context, uriString: String): Bitmap? {
    if (uriString.isBlank()) return null
    return try {
        val uri = Uri.parse(uriString)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                val maxSide = maxOf(info.size.width, info.size.height)
                decoder.setTargetSampleSize((maxSide / 360).coerceAtLeast(1))
            }
        } else {
            @Suppress("DEPRECATION")
            MediaStore.Images.Media.getBitmap(context.contentResolver, uri)
        }
    } catch (_: Exception) {
        null
    }
}
