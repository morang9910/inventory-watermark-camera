package com.inventory.watermarkcamera.data

import android.content.Context
import android.content.SharedPreferences
import com.inventory.watermarkcamera.BuildConfig
import com.inventory.watermarkcamera.model.AccentColorOption
import com.inventory.watermarkcamera.model.InventoryStatus
import com.inventory.watermarkcamera.model.TimeFormatOption
import com.inventory.watermarkcamera.model.WatermarkConfig
import com.inventory.watermarkcamera.model.WatermarkPosition
import com.inventory.watermarkcamera.model.WatermarkStyle
import org.json.JSONArray

class WatermarkPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): WatermarkConfig {
        val savedKey = prefs.getString(KEY_AMAP_WEB_KEY, null)
        val effectiveKey = savedKey ?: BuildConfig.DEFAULT_AMAP_WEB_KEY

        return WatermarkConfig(
            title = prefs.getString(KEY_TITLE, "资产盘点记录") ?: "资产盘点记录",
            showTitle = prefs.getBoolean(KEY_SHOW_TITLE, true),
            operatorName = prefs.getString(KEY_OPERATOR_NAME, "") ?: "",
            showOperator = prefs.getBoolean(KEY_SHOW_OPERATOR, true),
            showItemName = prefs.getBoolean(KEY_SHOW_ITEM_NAME, true),
            freeItemName = prefs.getString(KEY_FREE_ITEM_NAME, "") ?: "",
            showStatus = prefs.getBoolean(KEY_SHOW_STATUS, true),
            currentStatus = enumValueOfOrDefault(
                prefs.getString(KEY_CURRENT_STATUS, null),
                InventoryStatus.IN_STOCK
            ),
            autoAdvanceToNext = prefs.getBoolean(KEY_AUTO_ADVANCE, true),
            showShotProgress = prefs.getBoolean(KEY_SHOW_SHOT_PROGRESS, true),
            remark = prefs.getString(KEY_REMARK, "") ?: "",
            showRemark = prefs.getBoolean(KEY_SHOW_REMARK, true),
            clearRemarkAfterItem = prefs.getBoolean(KEY_CLEAR_REMARK_AFTER_ITEM, true),
            quickRemarkPresets = loadStringList(
                KEY_QUICK_REMARK_PRESETS,
                WatermarkConfig.DEFAULT_REMARK_PRESETS
            ),
            showTime = prefs.getBoolean(KEY_SHOW_TIME, true),
            timeFormat = enumValueOfOrDefault(
                prefs.getString(KEY_TIME_FORMAT, null),
                TimeFormatOption.FULL_SECONDS
            ),
            showAddress = prefs.getBoolean(KEY_SHOW_ADDRESS, true),
            showCoordinates = prefs.getBoolean(KEY_SHOW_COORDINATES, false),
            autoIncrementEnabled = prefs.getBoolean(KEY_AUTO_INCREMENT, true),
            numberPrefix = prefs.getString(KEY_NUMBER_PREFIX, "PD-") ?: "PD-",
            currentNumber = prefs.getInt(KEY_CURRENT_NUMBER, 1).coerceAtLeast(0),
            numberDigits = prefs.getInt(KEY_NUMBER_DIGITS, 3).coerceIn(1, 6),
            style = enumValueOfOrDefault(
                prefs.getString(KEY_STYLE, null),
                WatermarkStyle.CARD
            ),
            position = enumValueOfOrDefault(
                prefs.getString(KEY_POSITION, null),
                WatermarkPosition.BOTTOM_LEFT
            ),
            fontScale = prefs.getFloat(KEY_FONT_SCALE, 1.0f).coerceIn(0.6f, 1.6f),
            bgAlpha = prefs.getFloat(KEY_BG_ALPHA, 0.62f).coerceIn(0f, 0.85f),
            accentColor = enumValueOfOrDefault(
                prefs.getString(KEY_ACCENT_COLOR, null),
                AccentColorOption.BLUE
            ),
            amapWebKey = effectiveKey,
            manualAddressLocked = prefs.getBoolean(KEY_MANUAL_ADDRESS_LOCKED, false),
            manualAddress = prefs.getString(KEY_MANUAL_ADDRESS, "") ?: "",
            recentRemarks = loadStringList(KEY_RECENT_REMARKS, emptyList()),
            favoriteAddresses = loadStringList(KEY_FAVORITE_ADDRESSES, emptyList()),
            selectedItemId = prefs.getString(KEY_SELECTED_ITEM_ID, null)
        )
    }

    fun save(config: WatermarkConfig) {
        prefs.edit()
            .putString(KEY_TITLE, config.title)
            .putBoolean(KEY_SHOW_TITLE, config.showTitle)
            .putString(KEY_OPERATOR_NAME, config.operatorName)
            .putBoolean(KEY_SHOW_OPERATOR, config.showOperator)
            .putBoolean(KEY_SHOW_ITEM_NAME, config.showItemName)
            .putString(KEY_FREE_ITEM_NAME, config.freeItemName)
            .putBoolean(KEY_SHOW_STATUS, config.showStatus)
            .putString(KEY_CURRENT_STATUS, config.currentStatus.name)
            .putBoolean(KEY_AUTO_ADVANCE, config.autoAdvanceToNext)
            .putBoolean(KEY_SHOW_SHOT_PROGRESS, config.showShotProgress)
            .putString(KEY_REMARK, config.remark)
            .putBoolean(KEY_SHOW_REMARK, config.showRemark)
            .putBoolean(KEY_CLEAR_REMARK_AFTER_ITEM, config.clearRemarkAfterItem)
            .putString(KEY_QUICK_REMARK_PRESETS, encodeStringList(config.quickRemarkPresets))
            .putBoolean(KEY_SHOW_TIME, config.showTime)
            .putString(KEY_TIME_FORMAT, config.timeFormat.name)
            .putBoolean(KEY_SHOW_ADDRESS, config.showAddress)
            .putBoolean(KEY_SHOW_COORDINATES, config.showCoordinates)
            .putBoolean(KEY_AUTO_INCREMENT, config.autoIncrementEnabled)
            .putString(KEY_NUMBER_PREFIX, config.numberPrefix)
            .putInt(KEY_CURRENT_NUMBER, config.currentNumber)
            .putInt(KEY_NUMBER_DIGITS, config.numberDigits)
            .putString(KEY_STYLE, config.style.name)
            .putString(KEY_POSITION, config.position.name)
            .putFloat(KEY_FONT_SCALE, config.fontScale)
            .putFloat(KEY_BG_ALPHA, config.bgAlpha)
            .putString(KEY_ACCENT_COLOR, config.accentColor.name)
            .putString(KEY_AMAP_WEB_KEY, config.amapWebKey)
            .putBoolean(KEY_MANUAL_ADDRESS_LOCKED, config.manualAddressLocked)
            .putString(KEY_MANUAL_ADDRESS, config.manualAddress)
            .putString(KEY_RECENT_REMARKS, encodeStringList(config.recentRemarks))
            .putString(KEY_FAVORITE_ADDRESSES, encodeStringList(config.favoriteAddresses))
            .putString(KEY_SELECTED_ITEM_ID, config.selectedItemId)
            .apply()
    }

    private fun loadStringList(key: String, defaultList: List<String>): List<String> {
        val raw = prefs.getString(key, null) ?: return defaultList
        return try {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val item = array.optString(i).trim()
                    if (item.isNotEmpty()) add(item)
                }
            }
        } catch (_: Exception) {
            defaultList
        }
    }

    private fun encodeStringList(items: List<String>): String {
        val array = JSONArray()
        items.forEach { array.put(it) }
        return array.toString()
    }

    private inline fun <reified T : Enum<T>> enumValueOfOrDefault(
        name: String?,
        default: T
    ): T {
        if (name.isNullOrBlank()) return default
        return try {
            enumValueOf<T>(name)
        } catch (_: IllegalArgumentException) {
            default
        }
    }

    companion object {
        private const val PREFS_NAME = "inventory_watermark_prefs"
        private const val KEY_TITLE = "title"
        private const val KEY_SHOW_TITLE = "show_title"
        private const val KEY_OPERATOR_NAME = "operator_name"
        private const val KEY_SHOW_OPERATOR = "show_operator"
        private const val KEY_SHOW_ITEM_NAME = "show_item_name"
        private const val KEY_FREE_ITEM_NAME = "free_item_name"
        private const val KEY_SHOW_STATUS = "show_status"
        private const val KEY_CURRENT_STATUS = "current_status"
        private const val KEY_AUTO_ADVANCE = "auto_advance_to_next"
        private const val KEY_SHOW_SHOT_PROGRESS = "show_shot_progress"
        private const val KEY_REMARK = "remark"
        private const val KEY_SHOW_REMARK = "show_remark"
        private const val KEY_CLEAR_REMARK_AFTER_ITEM = "clear_remark_after_item"
        private const val KEY_QUICK_REMARK_PRESETS = "quick_remark_presets"
        private const val KEY_SHOW_TIME = "show_time"
        private const val KEY_TIME_FORMAT = "time_format"
        private const val KEY_SHOW_ADDRESS = "show_address"
        private const val KEY_SHOW_COORDINATES = "show_coordinates"
        private const val KEY_AUTO_INCREMENT = "auto_increment"
        private const val KEY_NUMBER_PREFIX = "number_prefix"
        private const val KEY_CURRENT_NUMBER = "current_number"
        private const val KEY_NUMBER_DIGITS = "number_digits"
        private const val KEY_STYLE = "style"
        private const val KEY_POSITION = "position"
        private const val KEY_FONT_SCALE = "font_scale"
        private const val KEY_BG_ALPHA = "bg_alpha"
        private const val KEY_ACCENT_COLOR = "accent_color"
        private const val KEY_AMAP_WEB_KEY = "amap_web_key"
        private const val KEY_MANUAL_ADDRESS_LOCKED = "manual_address_locked"
        private const val KEY_MANUAL_ADDRESS = "manual_address"
        private const val KEY_RECENT_REMARKS = "recent_remarks"
        private const val KEY_FAVORITE_ADDRESSES = "favorite_addresses"
        private const val KEY_SELECTED_ITEM_ID = "selected_item_id"
    }
}
