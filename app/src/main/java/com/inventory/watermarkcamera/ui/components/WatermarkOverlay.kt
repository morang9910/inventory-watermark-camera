package com.inventory.watermarkcamera.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.inventory.watermarkcamera.model.InventoryItem
import com.inventory.watermarkcamera.model.InventoryProject
import com.inventory.watermarkcamera.model.InventorySheet
import com.inventory.watermarkcamera.model.LocationState
import com.inventory.watermarkcamera.model.SpecialPhotoType
import com.inventory.watermarkcamera.model.WatermarkConfig
import com.inventory.watermarkcamera.model.WatermarkStyle

@Composable
fun WatermarkOverlay(
    config: WatermarkConfig,
    locationState: LocationState,
    currentTimeMillis: Long,
    activeProject: InventoryProject?,
    activeSheet: InventorySheet?,
    activeItem: InventoryItem?,
    multiShotIndex: Int? = null,
    multiShotTarget: Int? = null,
    specialType: SpecialPhotoType? = null,
    specialLabel: String = "",
    specialQuantity: String = "",
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val lines = config.buildWatermarkLines(
        timeMillis = currentTimeMillis,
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

    val scale = config.fontScale.coerceIn(0.6f, 1.6f)
    val maxWidthDp = (305f * maxOf(1f, scale * 0.92f)).dp
    val accentColor = Color(config.accentColor.argb)
    val bgColor = Color(0xFF0C1018).copy(alpha = config.bgAlpha.coerceIn(0f, 0.85f))
    val isMinimal = config.style == WatermarkStyle.MINIMAL
    val textShadow = Shadow(
        color = Color.Black.copy(alpha = if (isMinimal) 0.85f else 0.6f),
        offset = Offset(0f, 1.5f),
        blurRadius = if (isMinimal) 6f else 3f
    )

    val titleStyle = TextStyle(
        color = Color.White,
        fontSize = (14.5f * scale).sp,
        fontWeight = FontWeight.Bold,
        shadow = textShadow
    )
    val bodyStyle = TextStyle(
        color = Color.White.copy(alpha = 0.96f),
        fontSize = (11.5f * scale).sp,
        lineHeight = (15.5f * scale).sp,
        shadow = textShadow
    )

    when (config.style) {
        WatermarkStyle.CARD -> {
            Row(
                modifier = modifier
                    .widthIn(min = 130.dp, max = maxWidthDp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(bgColor)
                    .clickable(onClick = onClick)
                    .padding(horizontal = 10.dp, vertical = 8.dp)
                    .height(IntrinsicSize.Min),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(3.5.dp)
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(2.dp))
                        .background(accentColor)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    if (hasTitle) Text(text = titleText, style = titleStyle)
                    lines.forEach { line ->
                        Text(text = "${line.label}：${line.value}", style = bodyStyle)
                    }
                }
            }
        }

        WatermarkStyle.BANNER -> {
            Column(
                modifier = modifier
                    .widthIn(min = 140.dp, max = maxWidthDp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(bgColor)
                    .clickable(onClick = onClick)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(accentColor)
                        .padding(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Text(text = if (hasTitle) titleText else "盘点记录", style = titleStyle)
                }
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    lines.forEach { line ->
                        Text(text = "${line.label}：${line.value}", style = bodyStyle)
                    }
                }
            }
        }

        WatermarkStyle.MINIMAL -> {
            Column(
                modifier = modifier
                    .widthIn(min = 130.dp, max = maxWidthDp)
                    .clickable(onClick = onClick)
                    .padding(4.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                if (hasTitle) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(accentColor)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = titleText, style = titleStyle)
                    }
                }
                lines.forEach { line ->
                    Text(text = "${line.label}：${line.value}", style = bodyStyle)
                }
            }
        }
    }
}
