package com.inventory.watermarkcamera.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inventory.watermarkcamera.model.InventoryItem
import com.inventory.watermarkcamera.model.InventoryProject
import com.inventory.watermarkcamera.model.InventorySheet
import com.inventory.watermarkcamera.model.InventoryStatus
import com.inventory.watermarkcamera.model.SpecialPhotoType

private enum class PickerFilterTab(val label: String) {
    UNCOUNTED("待盘"),
    COUNTED("已盘"),
    ALL("全部")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InventoryPickerSheet(
    project: InventoryProject?,
    sheet: InventorySheet?,
    selectedItemId: String?,
    freeItemName: String,
    activeSpecialType: SpecialPhotoType? = null,
    onSelectSheet: (String) -> Unit,
    onSelectItem: (InventoryItem) -> Unit,
    onSelectFreeItem: (String) -> Unit,
    onSelectSpecialMode: ((SpecialPhotoType) -> Unit)? = null,
    onImportClick: (() -> Unit)?,
    onResetItem: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var searchQuery by remember { mutableStateOf("") }
    var activeTab by remember { mutableStateOf(PickerFilterTab.UNCOUNTED) }
    var freeInput by remember(freeItemName) { mutableStateOf(freeItemName) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.84f)
                .padding(horizontal = 18.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = sheet?.name ?: (project?.name ?: "选择当前盘点物品"),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (sheet != null) {
                        Text(
                            text = "已盘 ${sheet.countedCount} / ${sheet.totalCount}（在库 ${sheet.inStockCount} · 盘亏 ${sheet.missingCount} · 盘盈 ${sheet.surplusCount}）",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("关闭")
                }
            }

            // 专项拍照快捷入口（表外盘盈 / 盘点合影 / 环境全景 / 签字单据 / 其他照片）
            if (onSelectSpecialMode != null) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(vertical = 2.dp)
                ) {
                    items(SpecialPhotoType.entries) { type ->
                        val selected = activeSpecialType == type
                        val isSurplus = type == SpecialPhotoType.SURPLUS_ITEM
                        val accentColor = if (isSurplus) {
                            Color(InventoryStatus.SURPLUS.colorArgb)
                        } else {
                            Color(0xFF0EA5E9)
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) accentColor else accentColor.copy(alpha = 0.14f),
                            modifier = Modifier
                                .border(
                                    width = 1.dp,
                                    color = accentColor.copy(alpha = if (selected) 1f else 0.5f),
                                    shape = RoundedCornerShape(10.dp)
                                )
                                .clickable {
                                    onSelectSpecialMode(type)
                                    onDismiss()
                                }
                        ) {
                            Text(
                                text = if (isSurplus) "+ ${type.label}" else type.label,
                                color = if (selected) Color.White else accentColor,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            }

            // 同项目多 Sheet 快速切换栏
            if (project != null && project.sheets.size > 1) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    contentPadding = PaddingValues(vertical = 2.dp)
                ) {
                    items(project.sheets, key = { it.id }) { s ->
                        val selected = s.id == sheet?.id
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectSheet(s.id) },
                            label = { Text("${s.name} (${s.countedCount}/${s.totalCount})") }
                        )
                    }
                }
            }

            if (sheet != null && sheet.totalCount > 0) {
                LinearProgressIndicator(
                    progress = { sheet.countedCount.toFloat() / sheet.totalCount.toFloat() },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(RoundedCornerShape(3.dp))
                )
            }

            if (sheet == null) {
                if (onImportClick != null) {
                    Button(
                        onClick = onImportClick,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("导入 Excel / CSV 盘点表")
                    }
                }
                HorizontalDivider()
                Text(
                    text = "也可以直接手动填写表外 / 自由盘点物品名：",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = freeInput,
                        onValueChange = { freeInput = it },
                        modifier = Modifier.weight(1f),
                        singleLine = true,
                        label = { Text("物品名称") },
                        placeholder = { Text("例如：MacBook Pro 16寸") }
                    )
                    Button(
                        onClick = {
                            onSelectFreeItem(freeInput)
                            onDismiss()
                        }
                    ) {
                        Text("确认")
                    }
                }
                Spacer(Modifier.weight(1f))
            } else {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("搜索物品名称、序号、编号或任意列…") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "清空搜索")
                            }
                        }
                    }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = activeTab == PickerFilterTab.UNCOUNTED,
                            onClick = { activeTab = PickerFilterTab.UNCOUNTED },
                            label = { Text("待盘 (${sheet.uncountedCount})") }
                        )
                        FilterChip(
                            selected = activeTab == PickerFilterTab.COUNTED,
                            onClick = { activeTab = PickerFilterTab.COUNTED },
                            label = { Text("已盘 (${sheet.countedCount})") }
                        )
                        FilterChip(
                            selected = activeTab == PickerFilterTab.ALL,
                            onClick = { activeTab = PickerFilterTab.ALL },
                            label = { Text("全部") }
                        )
                    }
                    if (onSelectSpecialMode == null) {
                        TextButton(
                            onClick = {
                                onSelectFreeItem(freeInput)
                                onDismiss()
                            }
                        ) {
                            Text("表外物品")
                        }
                    }
                }

                val filteredItems = remember(sheet.items, activeTab, searchQuery) {
                    val query = searchQuery.trim().lowercase()
                    sheet.items.filter { item ->
                        val tabMatch = when (activeTab) {
                            PickerFilterTab.UNCOUNTED -> !item.counted
                            PickerFilterTab.COUNTED -> item.counted
                            PickerFilterTab.ALL -> true
                        }
                        val queryMatch = query.isEmpty() ||
                            item.originalColumns.any { it.lowercase().contains(query) }
                        tabMatch && queryMatch
                    }
                }

                if (filteredItems.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = when {
                                searchQuery.isNotBlank() -> "没有匹配「$searchQuery」的物品"
                                activeTab == PickerFilterTab.UNCOUNTED -> "🎉 本表所有物品都已盘点完成！"
                                else -> "暂无记录"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(filteredItems, key = { it.id }) { item ->
                            val isSelected = item.id == selectedItemId
                            PickerItemRow(
                                sheet = sheet,
                                item = item,
                                isSelected = isSelected,
                                onClick = {
                                    onSelectItem(item)
                                    onDismiss()
                                },
                                onReset = { onResetItem(item.id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PickerItemRow(
    sheet: InventorySheet,
    item: InventoryItem,
    isSelected: Boolean,
    onClick: () -> Unit,
    onReset: () -> Unit
) {
    val borderColor = if (isSelected) {
        MaterialTheme.colorScheme.primary
    } else {
        Color.White.copy(alpha = 0.08f)
    }
    val bgColor = if (isSelected) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(bgColor)
            .border(1.dp, borderColor, RoundedCornerShape(12.dp))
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
            val targetQty = item.expectedQuantity(sheet.quantityCol)
            val fieldsPreview = buildList {
                if (item.photoCount > 0) add("已拍 ${item.photoCount} 张")
                if (targetQty > 1) add("数量 $targetQty")
                item.watermarkFieldPairs(sheet.headers, sheet.watermarkCols)
                    .forEach { add("${it.first}:${it.second}") }
            }.joinToString(" · ")
            if (fieldsPreview.isNotBlank()) {
                Text(
                    text = fieldsPreview,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (targetQty > 1 && !item.counted) Color(0xFFFFB259) else MaterialTheme.colorScheme.onSurfaceVariant,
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
                    contentDescription = "重置为待盘",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        } else if (isSelected) {
            Text(
                text = "当前",
                color = MaterialTheme.colorScheme.primary,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
