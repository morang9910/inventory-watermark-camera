package com.inventory.watermarkcamera.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

class CoordTransformTest {

    @Test
    fun mainlandChinaCoordinateIsShiftedToGcj02() {
        // 北京天安门 WGS-84 参考坐标
        val wgsLat = 39.908722
        val wgsLng = 116.397499
        assertFalse(CoordTransform.isOutOfChina(wgsLat, wgsLng))

        val gcj = CoordTransform.wgs84ToGcj02(wgsLat, wgsLng)
        assertTrue(abs(gcj.latitude - wgsLat) > 0.0005)
        assertTrue(abs(gcj.longitude - wgsLng) > 0.004)
    }

    @Test
    fun overseasCoordinateRemainsUnchanged() {
        // 伦敦参考坐标
        val wgsLat = 51.5074
        val wgsLng = -0.1278
        assertTrue(CoordTransform.isOutOfChina(wgsLat, wgsLng))

        val gcj = CoordTransform.wgs84ToGcj02(wgsLat, wgsLng)
        assertEquals(wgsLat, gcj.latitude, 1e-9)
        assertEquals(wgsLng, gcj.longitude, 1e-9)
    }
}
