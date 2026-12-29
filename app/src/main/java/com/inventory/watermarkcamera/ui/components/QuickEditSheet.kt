package com.inventory.watermarkcamera.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.inventory.watermarkcamera.model.InventoryItem
import com.inventory.watermarkcamera.model.InventorySheet
import com.inventory.watermarkcamera.model.LocationState
import com.inventory.watermarkcamera.model.WatermarkConfig
import com.inventory.watermarkcamera.ui.WatermarkViewModel

/**
 * 点击相机顶部地址栏弹出的专注编辑面板：
 * - 首屏直接定位微调、室内锁定地址、收藏常用点位
 * - 仅在无盘点表的「随手拍」模式下，在下方附加自由物品名与自动递增编号设置
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuickEditSheet(
    config: WatermarkConfig,
    locationState: LocationState,
    activeSheet: InventorySheet?,
    activeItem: InventoryItem?,
    viewModel: WatermarkViewModel,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isFreeCameraMode = activeSheet == null && activeItem == null
    var numberInput by remember(config.currentNumber) {
        mutableStateOf(config.currentNumber.toString())
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (isFreeCameraMode) "地址与随手拍编号" else "地址微调与锁定",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                TextButton(onClick = onDismiss) {
                    Text("完成")
                }
            }

            // 1. 定位地址、室内防漂移锁定与常用点位（直达核心需求）
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "定位地址",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    TextButton(onClick = { viewModel.refreshLocation(forceRegeo = true) }) {
                        Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("重新定位")
                    }
                }

                Text(
                    text = "自动识别：${locationState.resolvedAddress.ifBlank { locationState.statusMessage }}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                val displayInput = config.manualAddress.ifBlank { locationState.resolvedAddress }
                OutlinedTextField(
                    value = config.manualAddress,
                    onValueChange = { viewModel.setManualAddress(it, lock = it.isNotBlank()) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("自定义 / 微调地址（留空则跟随定位）") },
                    placeholder = { Text(displayInput.ifBlank { "例如：XX办公楼 5楼研发区" }) },
                    maxLines = 2,
                    trailingIcon = {
                        if (config.manualAddress.isNotEmpty()) {
                            IconButton(onClick = { viewModel.useAutoAddress() }) {
                                Icon(Icons.Rounded.Close, contentDescription = "恢复自动地址")
                            }
                        }
                    }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (config.manualAddressLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = if (config.manualAddressLocked) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "锁定当前地址（室内盘点防漂移）",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Switch(
                        checked = config.manualAddressLocked,
                        onCheckedChange = { viewModel.setManualAddressLocked(it) }
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val effective = config.effectiveAddress(locationState)
                    OutlinedButton(
                        onClick = { viewModel.addFavoriteAddress(effective) },
                        enabled = effective.isNotBlank() && !effective.startsWith("正在获取") && !effective.startsWith("未获取")
                    ) {
                        Text("收藏当前地址")
                    }
                    if (config.manualAddress.isNotBlank() || config.manualAddressLocked) {
                        TextButton(onClick = { viewModel.useAutoAddress() }) {
                            Text("恢复自动定位")
                        }
                    }
                }

                if (config.favoriteAddresses.isNotEmpty()) {
                    Text(
                        text = "常用仓库 / 办公点位地址",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        config.favoriteAddresses.forEach { addr ->
                            InputChip(
                                selected = config.manualAddress == addr,
                                onClick = { viewModel.setManualAddress(addr, lock = true) },
                                label = { Text(addr) },
                                trailingIcon = {
                                    IconButton(
                                        onClick = { viewModel.removeFavoriteAddress(addr) },
                                        modifier = Modifier.size(18.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "移除收藏",
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                }
                            )
                        }
                    }
                }
            }

            // 2. 仅无盘点表（随手拍模式）下展示自由物品名与自动递增编号，项目盘点时零干扰
            if (isFreeCameraMode) {
                HorizontalDivider()

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "随手拍物品名称与编号",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    OutlinedTextField(
                        value = config.freeItemName,
                        onValueChange = { viewModel.updateFreeItemName(it) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("物品名称（选填）") },
                        placeholder = { Text("例如：MacBook Pro 16寸") },
                        trailingIcon = {
                            if (config.freeItemName.isNotEmpty()) {
                                IconButton(onClick = { viewModel.updateFreeItemName("") }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "清空物品名")
                                }
                            }
                        }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "自动递增编号",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = if (config.autoIncrementEnabled) {
                                    "下一张自动编号：${config.formattedNumber()}"
                                } else {
                                    "已关闭"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Switch(
                            checked = config.autoIncrementEnabled,
                            onCheckedChange = { viewModel.setAutoIncrementEnabled(it) }
                        )
                    }

                    if (config.autoIncrementEnabled) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = config.numberPrefix,
                                onValueChange = { viewModel.setNumberPrefix(it) },
                                modifier = Modifier.weight(1f),
                                singleLine = true,
                                label = { Text("前缀") },
                                placeholder = { Text("如 PD-") }
                            )
                            OutlinedTextField(
                                value = numberInput,
                                onValueChange = { value ->
                                    val filtered = value.filter { it.isDigit() }.take(6)
                                    numberInput = filtered
                                    filtered.toIntOrNull()?.let { viewModel.setCurrentNumber(it) }
                                },
                                modifier = Modifier.weight(0.9f),
                                singleLine = true,
                                label = { Text("当前序号") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(onClick = { viewModel.stepNumber(-1) }) {
                                Icon(Icons.Rounded.Remove, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("减一")
                            }
                            OutlinedButton(onClick = { viewModel.stepNumber(1) }) {
                                Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("加一")
                            }
                            OutlinedButton(onClick = { viewModel.resetNumber() }) {
                                Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("重置 1")
                            }
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "补零位数：",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            listOf(2, 3, 4).forEach { digits ->
                                FilterChip(
                                    selected = config.numberDigits == digits,
                                    onClick = { viewModel.setNumberDigits(digits) },
                                    label = { Text("${digits}位") }
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(6.dp))
        }
    }
}
