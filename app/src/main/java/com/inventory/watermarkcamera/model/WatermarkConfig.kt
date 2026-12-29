package com.inventory.watermarkcamera.model

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class WatermarkStyle(val label: String) {
    CARD("工程卡片"),
    BANNER("经典标题条"),
    MINIMAL("极简白字")
}

enum class WatermarkPosition(val label: String) {
    BOTTOM_LEFT("左下角"),
    BOTTOM_RIGHT("右下角"),
    TOP_LEFT("左上角"),
    TOP_RIGHT("右上角")
}

enum class TimeFormatOption(val label: String, val pattern: String) {
    FULL_SECONDS("年-月-日 时:分:秒", "yyyy-MM-dd HH:mm:ss"),
    FULL_WITH_WEEK("含星期", "yyyy-MM-dd EEEE HH:mm:ss"),
    COMPACT("简洁到分钟", "yyyy/MM/dd HH:mm")
}

enum class AccentColorOption(val label: String, val argb: Long) {
    BLUE("工程蓝", 0xFF165DFFL),
    ORANGE("警示橙", 0xFFFF7D00L),
    GREEN("盘点绿", 0xFF00B42AL),
    RED("醒目红", 0xFFF53F3FL),
    SLATE("商务灰", 0xFF4E5969L)
}

data class WatermarkLine(
    val label: String,
    val value: String
)

data class LocationState(
    val latitudeWgs84: Double? = null,
    val longitudeWgs84: Double? = null,
    val latitudeGcj02: Double? = null,
    val longitudeGcj02: Double? = null,
    val accuracyMeters: Float? = null,
    val resolvedAddress: String = "",
    val poiName: String = "",
    val sourceLabel: String = "",
    val isLoading: Boolean = false,
    val statusMessage: String = "等待定位"
) {
    val hasCoordinates: Boolean
        get() = latitudeGcj02 != null && longitudeGcj02 != null

    fun formattedCoordinates(): String {
        val lat = latitudeGcj02 ?: latitudeWgs84 ?: return ""
        val lng = longitudeGcj02 ?: longitudeWgs84 ?: return ""
        return String.format(Locale.US, "%.6f, %.6f", lat, lng)
    }
}

data class WatermarkConfig(
    val title: String = "资产盘点记录",
    val showTitle: Boolean = true,
    val operatorName: String = "",
    val showOperator: Boolean = true,
    val showItemName: Boolean = true,
    val freeItemName: String = "",
    val showStatus: Boolean = true,
    val currentStatus: InventoryStatus = InventoryStatus.IN_STOCK,
    val autoAdvanceToNext: Boolean = true,
    val showShotProgress: Boolean = true,
    val remark: String = "",
    val showRemark: Boolean = true,
    val clearRemarkAfterItem: Boolean = true,
    val quickRemarkPresets: List<String> = DEFAULT_REMARK_PRESETS,
    val showTime: Boolean = true,
    val timeFormat: TimeFormatOption = TimeFormatOption.FULL_SECONDS,
    val showAddress: Boolean = true,
    val showCoordinates: Boolean = false,
    val autoIncrementEnabled: Boolean = true,
    val numberPrefix: String = "PD-",
    val currentNumber: Int = 1,
    val numberDigits: Int = 3,
    val style: WatermarkStyle = WatermarkStyle.CARD,
    val position: WatermarkPosition = WatermarkPosition.BOTTOM_LEFT,
    val fontScale: Float = 1.0f,
    val bgAlpha: Float = 0.62f,
    val accentColor: AccentColorOption = AccentColorOption.BLUE,
    val amapWebKey: String = "",
    val manualAddressLocked: Boolean = false,
    val manualAddress: String = "",
    val recentRemarks: List<String> = emptyList(),
    val favoriteAddresses: List<String> = emptyList(),
    val selectedItemId: String? = null
) {
    fun formattedNumber(): String {
        val safeDigits = numberDigits.coerceIn(1, 6)
        val safeNum = currentNumber.coerceAtLeast(0)
        return "$numberPrefix${safeNum.toString().padStart(safeDigits, '0')}"
    }

    fun formatTimestamp(timeMillis: Long): String {
        val formatter = SimpleDateFormat(timeFormat.pattern, Locale.CHINA)
        return formatter.format(Date(timeMillis))
    }

    fun effectiveTitle(
        activeProject: InventoryProject?,
        activeSheet: InventorySheet?,
        specialType: SpecialPhotoType? = null
    ): String {
        return when {
            activeProject != null && specialType != null ->
                "${activeProject.name} · ${specialType.label}"
            activeProject != null && activeSheet != null && activeProject.sheets.size > 1 ->
                "${activeProject.name} · ${activeSheet.name}"
            activeProject != null -> activeProject.name
            else -> title.trim()
        }
    }

    fun effectiveOperator(activeProject: InventoryProject?): String {
        return activeProject?.operatorName?.trim()?.takeIf { it.isNotEmpty() }
            ?: operatorName.trim()
    }

    fun effectiveAddress(locationState: LocationState): String {
        if (manualAddressLocked && manualAddress.isNotBlank()) {
            return manualAddress.trim()
        }
        if (manualAddress.isNotBlank()) {
            return manualAddress.trim()
        }
        if (locationState.resolvedAddress.isNotBlank()) {
            return locationState.resolvedAddress
        }
        if (locationState.hasCoordinates) {
            return "坐标 ${locationState.formattedCoordinates()}"
        }
        return if (locationState.isLoading) "正在获取位置…" else "未获取地址（点击可手动输入）"
    }

    fun buildWatermarkLines(
        timeMillis: Long,
        locationState: LocationState,
        activeProject: InventoryProject? = null,
        activeSheet: InventorySheet? = null,
        activeItem: InventoryItem? = null,
        multiShotIndex: Int? = null,
        multiShotTarget: Int? = null,
        specialType: SpecialPhotoType? = null,
        specialLabel: String = "",
        specialQuantity: String = ""
    ): List<WatermarkLine> {
        val lines = mutableListOf<WatermarkLine>()

        if (specialType != null) {
            // 专项拍照模式（盘点合影 / 环境全景 / 签字单据 / 表外盘盈 / 其他照片）：不混入表内物品列
            val cleanLabel = specialLabel.trim()
            if (specialType == SpecialPhotoType.SURPLUS_ITEM) {
                lines.add(WatermarkLine("类型", specialType.label))
                if (cleanLabel.isNotEmpty()) {
                    lines.add(WatermarkLine("物品", cleanLabel))
                }
                if (specialQuantity.trim().isNotEmpty()) {
                    lines.add(WatermarkLine("数量", specialQuantity.trim()))
                }
                if (showStatus) {
                    lines.add(WatermarkLine("状态", InventoryStatus.SURPLUS.label))
                }
            } else {
                val categoryText = if (cleanLabel.isNotEmpty() && cleanLabel != specialType.label) {
                    "${specialType.label}（$cleanLabel）"
                } else {
                    specialType.label
                }
                lines.add(WatermarkLine("类别", categoryText))
            }
        } else {
            if (activeSheet != null && activeItem != null) {
                if (showItemName) {
                    val pairs = activeItem.watermarkFieldPairs(
                        headers = activeSheet.headers,
                        watermarkCols = activeSheet.watermarkCols
                    )
                    if (pairs.isNotEmpty()) {
                        pairs.forEach { (header, value) ->
                            lines.add(WatermarkLine(header, value))
                        }
                    } else {
                        lines.add(
                            WatermarkLine(
                                "物品",
                                activeItem.displayLabel(activeSheet)
                            )
                        )
                    }
                }
            } else {
                if (showItemName && freeItemName.isNotBlank()) {
                    lines.add(WatermarkLine("物品", freeItemName.trim()))
                }
                if (autoIncrementEnabled) {
                    lines.add(WatermarkLine("编号", formattedNumber()))
                }
            }

            if (showShotProgress && multiShotIndex != null && multiShotIndex >= 1) {
                val progressText = if (multiShotTarget != null && multiShotTarget > 1) {
                    "第 $multiShotIndex / $multiShotTarget 张"
                } else {
                    "第 $multiShotIndex 张"
                }
                lines.add(WatermarkLine("连拍", progressText))
            }

            if (showStatus) {
                lines.add(WatermarkLine("状态", currentStatus.label))
            }
        }

        if (showTime) {
            lines.add(WatermarkLine("时间", formatTimestamp(timeMillis)))
        }

        if (showAddress) {
            lines.add(WatermarkLine("地点", effectiveAddress(locationState)))
        }

        if (showCoordinates && locationState.hasCoordinates) {
            lines.add(WatermarkLine("经纬", locationState.formattedCoordinates()))
        }

        val op = effectiveOperator(activeProject)
        if (showOperator && op.isNotEmpty()) {
            lines.add(WatermarkLine("盘点人", op))
        }

        if (showRemark && remark.isNotBlank()) {
            lines.add(WatermarkLine("备注", remark.trim()))
        }

        return lines
    }

    companion object {
        val DEFAULT_REMARK_PRESETS = listOf(
            "缺配件",
            "外观划痕",
            "标签模糊",
            "借用中",
            "待维修",
            "已贴新标"
        )
    }
}
