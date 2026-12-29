package com.inventory.watermarkcamera.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inventory.watermarkcamera.model.AccentColorOption
import com.inventory.watermarkcamera.model.InventoryItem
import com.inventory.watermarkcamera.model.InventoryProject
import com.inventory.watermarkcamera.model.InventorySheet
import com.inventory.watermarkcamera.model.LocationState
import com.inventory.watermarkcamera.model.TimeFormatOption
import com.inventory.watermarkcamera.model.WatermarkConfig
import com.inventory.watermarkcamera.model.WatermarkPosition
import com.inventory.watermarkcamera.model.WatermarkStyle
import com.inventory.watermarkcamera.ui.WatermarkViewModel
import kotlin.math.roundToInt

private enum class SettingsPage(val title: String) {
    MENU("设置"),
    BEHAVIOR("盘点拍摄习惯"),
    LOCATION("定位与高德配置"),
    WATERMARK("水印设置")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsSheet(
    config: WatermarkConfig,
    locationState: LocationState,
    viewModel: WatermarkViewModel,
    activeProject: InventoryProject? = null,
    activeSheet: InventorySheet? = null,
    activeItem: InventoryItem? = null,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var currentPage by remember { mutableStateOf(SettingsPage.MENU) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(
                    if (currentPage == SettingsPage.MENU) Modifier else Modifier.fillMaxHeight(0.86f)
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (currentPage != SettingsPage.MENU) {
                        IconButton(onClick = { currentPage = SettingsPage.MENU }) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "返回设置菜单"
                            )
                        }
                    } else {
                        Spacer(Modifier.size(8.dp))
                    }
                    Text(
                        text = currentPage.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                }
                TextButton(onClick = onDismiss) {
                    Text("完成", fontWeight = FontWeight.SemiBold)
                }
            }

            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            when (currentPage) {
                SettingsPage.MENU -> {
                    SettingsMenuHome(
                        config = config,
                        locationState = locationState,
                        onOpenPage = { currentPage = it }
                    )
                }

                SettingsPage.BEHAVIOR -> {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        BehaviorSettingsContent(config = config, viewModel = viewModel)
                        Spacer(Modifier.height(12.dp))
                    }
                }

                SettingsPage.LOCATION -> {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        LocationSettingsContent(
                            config = config,
                            locationState = locationState,
                            viewModel = viewModel
                        )
                        Spacer(Modifier.height(12.dp))
                    }
                }

                SettingsPage.WATERMARK -> {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        WatermarkSettingsContent(config = config, viewModel = viewModel)
                        LiveWatermarkPreviewCard(
                            config = config,
                            locationState = locationState,
                            activeProject = activeProject,
                            activeSheet = activeSheet,
                            activeItem = activeItem
                        )
                        Spacer(Modifier.height(12.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsMenuHome(
    config: WatermarkConfig,
    locationState: LocationState,
    onOpenPage: (SettingsPage) -> Unit
) {
    val enabledFieldCount = listOf(
        config.showTitle,
        config.showItemName,
        config.showStatus,
        config.showShotProgress,
        config.showTime,
        config.showAddress,
        config.showCoordinates,
        config.showOperator,
        config.showRemark
    ).count { it }

    val locationSummary = when {
        config.amapWebKey.isNotBlank() -> "已配置高德 Web服务 Key"
        locationState.sourceLabel.isNotBlank() -> "当前使用：${locationState.sourceLabel}"
        else -> "手机系统默认定位"
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .padding(bottom = 18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        SettingsMenuRow(
            icon = Icons.Rounded.CameraAlt,
            iconTint = Color(0xFFFF7D00),
            title = "盘点拍摄习惯",
            subtitle = if (config.autoAdvanceToNext) "拍完自动跳下一项：开" else "拍完自动跳下一项：关",
            onClick = { onOpenPage(SettingsPage.BEHAVIOR) }
        )
        SettingsMenuRow(
            icon = Icons.Rounded.LocationOn,
            iconTint = Color(0xFF9E7BFF),
            title = "定位与高德配置",
            subtitle = locationSummary,
            onClick = { onOpenPage(SettingsPage.LOCATION) }
        )
        SettingsMenuRow(
            icon = Icons.Rounded.Palette,
            iconTint = Color(0xFF4080FF),
            title = "水印设置",
            subtitle = "${config.style.label} · ${(config.fontScale * 100).roundToInt()}% · ${config.position.label} · ${enabledFieldCount}项字段",
            onClick = { onOpenPage(SettingsPage.WATERMARK) }
        )
    }
}

@Composable
private fun SettingsMenuRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
            .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(iconTint.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun BehaviorSettingsContent(
    config: WatermarkConfig,
    viewModel: WatermarkViewModel
) {
    SettingsSectionCard(title = "连拍与过账行为") {
        SettingSwitchItem(
            title = "拍完自动跳到下一项",
            subtitle = "单拍拍完 1 张自动切到下一条待盘物品（连拍时由你点「下一项」切换）",
            checked = config.autoAdvanceToNext,
            onCheckedChange = { viewModel.setAutoAdvanceToNext(it) }
        )
        HorizontalDivider()
        SettingSwitchItem(
            title = "随手拍启用自动递增编号",
            subtitle = "仅在无盘点表的自由拍照模式下自动生成 ${config.formattedNumber()}",
            checked = config.autoIncrementEnabled,
            onCheckedChange = { viewModel.setAutoIncrementEnabled(it) }
        )
    }
}

@Composable
private fun LocationSettingsContent(
    config: WatermarkConfig,
    locationState: LocationState,
    viewModel: WatermarkViewModel
) {
    var amapKeyDraft by remember(config.amapWebKey) { mutableStateOf(config.amapWebKey) }

    SettingsSectionCard(title = "当前定位状态") {
        Text(
            text = locationState.resolvedAddress.ifBlank { locationState.statusMessage },
            style = MaterialTheme.typography.bodyMedium
        )
        if (locationState.hasCoordinates) {
            Text(
                text = "经纬度：${locationState.formattedCoordinates()}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    SettingsSectionCard(title = "高德地图定位增强（选配）") {
        Text(
            text = "默认已自动使用手机系统定位解析；如需更细的园区/建筑 POI 名称，可填入高德「Web服务」Key。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedTextField(
            value = amapKeyDraft,
            onValueChange = { amapKeyDraft = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("高德 Web服务 Key") },
            placeholder = { Text("选填，粘贴 32 位高德 Web服务 Key") }
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(onClick = { viewModel.setAmapWebKey(amapKeyDraft) }) {
                Text("保存并测试")
            }
            Text(
                text = locationState.statusMessage,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WatermarkSettingsContent(
    config: WatermarkConfig,
    viewModel: WatermarkViewModel
) {
    // 1. 水印显示字段与时间格式
    SettingsSectionCard(title = "显示字段") {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FieldToggleChip("项目/标题", config.showTitle) { viewModel.setShowTitle(it) }
            FieldToggleChip("物品/表格列", config.showItemName) { viewModel.setShowItemName(it) }
            FieldToggleChip("盘点状态", config.showStatus) { viewModel.setShowStatus(it) }
            FieldToggleChip("连拍拍次", config.showShotProgress) { viewModel.setShowShotProgress(it) }
            FieldToggleChip("拍摄时间", config.showTime) { viewModel.setShowTime(it) }
            FieldToggleChip("拍摄地址", config.showAddress) { viewModel.setShowAddress(it) }
            FieldToggleChip("经纬度", config.showCoordinates) { viewModel.setShowCoordinates(it) }
            FieldToggleChip("盘点人", config.showOperator) { viewModel.setShowOperator(it) }
            FieldToggleChip("备注", config.showRemark) { viewModel.setShowRemark(it) }
        }

        if (config.showTime) {
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            Text(
                text = "时间格式",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TimeFormatOption.entries.forEach { option ->
                    FilterChip(
                        selected = config.timeFormat == option,
                        onClick = { viewModel.setTimeFormat(option) },
                        label = { Text(option.label) }
                    )
                }
            }
        }
    }

    // 2. 水印外观：无极大小调节 + 风格 + 主题色 + 透明度
    SettingsSectionCard(title = "大小与风格") {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("水印大小", style = MaterialTheme.typography.bodySmall)
                Text(
                    text = "${(config.fontScale * 100).roundToInt()}%",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Slider(
                value = config.fontScale.coerceIn(0.6f, 1.6f),
                onValueChange = { viewModel.setFontScale(it) },
                valueRange = 0.6f..1.6f
            )
        }

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            WatermarkStyle.entries.forEach { style ->
                FilterChip(
                    selected = config.style == style,
                    onClick = { viewModel.setStyle(style) },
                    label = { Text(style.label) }
                )
            }
        }

        Row(
            modifier = Modifier.padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AccentColorOption.entries.forEach { option ->
                val selected = config.accentColor == option
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(Color(option.argb))
                        .border(
                            width = if (selected) 2.5.dp else 1.dp,
                            color = if (selected) Color.White else Color.White.copy(alpha = 0.25f),
                            shape = CircleShape
                        )
                        .clickable { viewModel.setAccentColor(option) },
                    contentAlignment = Alignment.Center
                ) {
                    if (selected) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = option.label,
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        if (config.style != WatermarkStyle.MINIMAL) {
            Column(modifier = Modifier.padding(top = 4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("底框不透明度", style = MaterialTheme.typography.bodySmall)
                    Text(
                        text = "${(config.bgAlpha * 100).roundToInt()}%",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Slider(
                    value = config.bgAlpha,
                    onValueChange = { viewModel.setBgAlpha(it) },
                    valueRange = 0f..0.85f
                )
            }
        }
    }

    // 3. 四角位置
    SettingsSectionCard(title = "水印位置（横拍时自动对齐横画面对应角）") {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PositionBoxButton(
                    position = WatermarkPosition.TOP_LEFT,
                    selected = config.position == WatermarkPosition.TOP_LEFT,
                    onClick = { viewModel.setPosition(WatermarkPosition.TOP_LEFT) },
                    modifier = Modifier.weight(1f)
                )
                PositionBoxButton(
                    position = WatermarkPosition.TOP_RIGHT,
                    selected = config.position == WatermarkPosition.TOP_RIGHT,
                    onClick = { viewModel.setPosition(WatermarkPosition.TOP_RIGHT) },
                    modifier = Modifier.weight(1f)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PositionBoxButton(
                    position = WatermarkPosition.BOTTOM_LEFT,
                    selected = config.position == WatermarkPosition.BOTTOM_LEFT,
                    onClick = { viewModel.setPosition(WatermarkPosition.BOTTOM_LEFT) },
                    modifier = Modifier.weight(1f)
                )
                PositionBoxButton(
                    position = WatermarkPosition.BOTTOM_RIGHT,
                    selected = config.position == WatermarkPosition.BOTTOM_RIGHT,
                    onClick = { viewModel.setPosition(WatermarkPosition.BOTTOM_RIGHT) },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    // 4. 随手拍默认文字
    SettingsSectionCard(title = "随手拍默认文字（项目内优先用项目信息）") {
        OutlinedTextField(
            value = config.title,
            onValueChange = { viewModel.updateTitle(it) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("默认水印标题") },
            placeholder = { Text("例如：资产盘点记录") }
        )
        OutlinedTextField(
            value = config.operatorName,
            onValueChange = { viewModel.updateOperatorName(it) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("默认盘点人（留空不显示）") },
            placeholder = { Text("例如：张工") }
        )
    }
}

@Composable
private fun LiveWatermarkPreviewCard(
    config: WatermarkConfig,
    locationState: LocationState,
    activeProject: InventoryProject?,
    activeSheet: InventorySheet?,
    activeItem: InventoryItem?,
    modifier: Modifier = Modifier
) {
    val previewConfig = remember(config, activeItem) {
        if (activeItem == null && config.freeItemName.isBlank()) {
            config.copy(
                freeItemName = "MacBook Pro 16寸（示例）",
                remark = config.remark.ifBlank { "示例备注" }
            )
        } else {
            config
        }
    }
    val previewLocation = remember(locationState) {
        if (locationState.resolvedAddress.isBlank() && !locationState.hasCoordinates) {
            locationState.copy(resolvedAddress = "当前位置预览（示例地址）")
        } else {
            locationState
        }
    }
    val alignment = when (config.position) {
        WatermarkPosition.BOTTOM_LEFT -> Alignment.BottomStart
        WatermarkPosition.BOTTOM_RIGHT -> Alignment.BottomEnd
        WatermarkPosition.TOP_LEFT -> Alignment.TopStart
        WatermarkPosition.TOP_RIGHT -> Alignment.TopEnd
    }
    val now = remember { System.currentTimeMillis() }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "效果实时预览",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "${(config.fontScale * 100).roundToInt()}% · ${config.position.label}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 190.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            Color(0xFF1F2B3E),
                            Color(0xFF2D3A4F),
                            Color(0xFF1A2230)
                        )
                    )
                )
                .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(14.dp))
                .padding(12.dp)
        ) {
            WatermarkOverlay(
                config = previewConfig,
                locationState = previewLocation,
                currentTimeMillis = now,
                activeProject = activeProject,
                activeSheet = activeSheet,
                activeItem = activeItem,
                multiShotIndex = if (config.showShotProgress) 1 else null,
                multiShotTarget = null,
                onClick = {},
                modifier = Modifier.align(alignment)
            )
        }
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
            .border(1.dp, Color.White.copy(alpha = 0.06f), RoundedCornerShape(14.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )
        content()
    }
}

@Composable
private fun PositionBoxButton(
    position: WatermarkPosition,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
        modifier = modifier
            .border(
                width = if (selected) 0.dp else 1.dp,
                color = Color.White.copy(alpha = 0.12f),
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier.padding(vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = position.label,
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
            )
        }
    }
}

@Composable
private fun FieldToggleChip(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    FilterChip(
        selected = checked,
        onClick = { onCheckedChange(!checked) },
        leadingIcon = if (checked) {
            {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            }
        } else {
            null
        },
        label = { Text(label) }
    )
}

@Composable
private fun SettingSwitchItem(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
