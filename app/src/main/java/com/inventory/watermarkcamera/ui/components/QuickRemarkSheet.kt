package com.inventory.watermarkcamera.ui.components

import android.app.Activity
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inventory.watermarkcamera.model.WatermarkConfig
import com.inventory.watermarkcamera.ui.WatermarkViewModel
import kotlinx.coroutines.delay

/**
 * 轻量极速「快速备注」弹窗：
 * - 自动聚焦拉起输入法，回车即确认回相机
 * - 支持一键语音转文字输入
 * - 支持快捷短语点选填入/追加、自由增删常用词及最近备注一键复用
 * - 支持「拍完当前物品自动清空」防串味开关
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun QuickRemarkSheet(
    config: WatermarkConfig,
    viewModel: WatermarkViewModel,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val focusRequester = remember { FocusRequester() }

    val speechLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spoken = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull()
                ?.trim()
                .orEmpty()
            if (spoken.isNotEmpty()) {
                val cur = config.remark.trim()
                val merged = if (cur.isEmpty()) spoken else "$cur $spoken"
                viewModel.updateRemark(merged)
            }
        }
    }

    val startVoiceInput: () -> Unit = {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN")
            putExtra(RecognizerIntent.EXTRA_PROMPT, "请说出备注内容…")
        }
        try {
            speechLauncher.launch(intent)
        } catch (_: Exception) {
            Toast.makeText(context, "当前系统未启用语音识别服务，可直接用输入法语音键", Toast.LENGTH_SHORT).show()
        }
    }

    LaunchedEffect(Unit) {
        delay(120L)
        try {
            focusRequester.requestFocus()
        } catch (_: Exception) {
            // Ignore focus request failures if dismissed quickly
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 22.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 顶部：标题 + 存常用 + 确定
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "快速备注",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val trimmed = config.remark.trim()
                    if (trimmed.isNotEmpty() && !config.quickRemarkPresets.contains(trimmed)) {
                        TextButton(onClick = { viewModel.addQuickRemarkPreset(trimmed) }) {
                            Icon(
                                imageVector = Icons.Rounded.BookmarkAdd,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(3.dp))
                            Text("存为快捷词", fontSize = 12.5.sp)
                        }
                    }
                    Button(onClick = onDismiss) {
                        Text("确定")
                    }
                }
            }

            // 输入框 + 语音麦克风 + 清空
            OutlinedTextField(
                value = config.remark,
                onValueChange = { viewModel.updateRemark(it) },
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
                singleLine = true,
                placeholder = { Text("输入备注，或点右侧语音/下方快捷短语…") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onDismiss() }),
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (config.remark.isNotEmpty()) {
                            IconButton(onClick = { viewModel.updateRemark("") }) {
                                Icon(Icons.Rounded.Close, contentDescription = "清空备注")
                            }
                        }
                        IconButton(onClick = startVoiceInput) {
                            Icon(
                                imageVector = Icons.Rounded.Mic,
                                contentDescription = "语音输入备注",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            )

            // 快捷短语（点选直接填入/拼接，不覆盖已有字，点 × 删除）
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "快捷短语（点击填入/追加，点 × 可移除）",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    config.quickRemarkPresets.forEach { phrase ->
                        val active = config.remark.contains(phrase)
                        InputChip(
                            selected = active,
                            onClick = {
                                val cur = config.remark.trim()
                                val next = when {
                                    cur.isEmpty() -> phrase
                                    cur.contains(phrase) -> cur
                                    else -> "$cur $phrase"
                                }
                                viewModel.updateRemark(next)
                            },
                            label = { Text(phrase, fontSize = 12.5.sp) },
                            trailingIcon = {
                                IconButton(
                                    onClick = { viewModel.removeQuickRemarkPreset(phrase) },
                                    modifier = Modifier.size(18.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "删除快捷短语",
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        )
                    }
                }
            }

            // 最近备注一键复用
            if (config.recentRemarks.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "最近备注（点选直接套用）",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        config.recentRemarks.forEach { recent ->
                            AssistChip(
                                onClick = {
                                    viewModel.updateRemark(recent)
                                    onDismiss()
                                },
                                label = { Text(recent, fontSize = 12.5.sp) }
                            )
                        }
                    }
                }
            }

            // 拍完当前物品自动清空开关（防止上一件备注误印到下一件）
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "拍完当前物品自动清空",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = if (config.clearRemarkAfterItem) {
                            "单件有效：同件连拍保留，切下一件自动清空"
                        } else {
                            "持续保留：连续拍多件物品都沿用此备注"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Switch(
                    checked = config.clearRemarkAfterItem,
                    onCheckedChange = { viewModel.setClearRemarkAfterItem(it) }
                )
            }

            Spacer(Modifier.height(4.dp))
        }
    }
}
