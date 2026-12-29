package com.inventory.watermarkcamera.location

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

data class LatLng(
    val latitude: Double,
    val longitude: Double
)

/**
 * 标准 WGS-84（Android GPS 原始坐标）转 GCJ-02（高德火星坐标）转换工具。
 * 中国大陆以外区域不做偏移处理。
 */
object CoordTransform {
    private const val AXIS_A = 6378245.0
    private const val ECCENTRICITY_SQ = 0.00669342162296594323

    fun wgs84ToGcj02(wgsLat: Double, wgsLng: Double): LatLng {
        if (isOutOfChina(wgsLat, wgsLng)) {
            return LatLng(wgsLat, wgsLng)
        }
        var dLat = transformLat(wgsLng - 105.0, wgsLat - 35.0)
        var dLng = transformLng(wgsLng - 105.0, wgsLat - 35.0)
        val radLat = wgsLat / 180.0 * PI
        var magic = sin(radLat)
        magic = 1.0 - ECCENTRICITY_SQ * magic * magic
        val sqrtMagic = sqrt(magic)
        dLat = (dLat * 180.0) / ((AXIS_A * (1.0 - ECCENTRICITY_SQ)) / (magic * sqrtMagic) * PI)
        dLng = (dLng * 180.0) / (AXIS_A / sqrtMagic * cos(radLat) * PI)
        return LatLng(wgsLat + dLat, wgsLng + dLng)
    }

    fun isOutOfChina(lat: Double, lng: Double): Boolean {
        return lng < 72.004 || lng > 137.8347 || lat < 0.8293 || lat > 55.8271
    }

    private fun transformLat(x: Double, y: Double): Double {
        var ret = -100.0 + 2.0 * x + 3.0 * y + 0.2 * y * y + 0.1 * x * y + 0.2 * sqrt(abs(x))
        ret += (20.0 * sin(6.0 * x * PI) + 20.0 * sin(2.0 * x * PI)) * 2.0 / 3.0
        ret += (20.0 * sin(y * PI) + 40.0 * sin(y / 3.0 * PI)) * 2.0 / 3.0
        ret += (160.0 * sin(y / 12.0 * PI) + 320.0 * sin(y * PI / 30.0)) * 2.0 / 3.0
        return ret
    }

    private fun transformLng(x: Double, y: Double): Double {
        var ret = 300.0 + x + 2.0 * y + 0.1 * x * x + 0.1 * x * y + 0.1 * sqrt(abs(x))
        ret += (20.0 * sin(6.0 * x * PI) + 20.0 * sin(2.0 * x * PI)) * 2.0 / 3.0
        ret += (20.0 * sin(x * PI) + 40.0 * sin(x / 3.0 * PI)) * 2.0 / 3.0
        ret += (150.0 * sin(x / 12.0 * PI) + 300.0 * sin(x / 30.0 * PI)) * 2.0 / 3.0
        return ret
    }
}
