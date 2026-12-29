package com.inventory.watermarkcamera.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WatermarkConfigTest {

    @Test
    fun formattedNumberPadsCorrectly() {
        val config = WatermarkConfig(
            numberPrefix = "PD-",
            currentNumber = 7,
            numberDigits = 3
        )
        assertEquals("PD-007", config.formattedNumber())
    }

    @Test
    fun lockedManualAddressOverridesAutoLocation() {
        val loc = LocationState(resolvedAddress = "上海市浦东新区张江高科技园区")
        val config = WatermarkConfig(
            manualAddress = "A区3号仓库 2楼货架",
            manualAddressLocked = true
        )
        assertEquals("A区3号仓库 2楼货架", config.effectiveAddress(loc))
    }

    @Test
    fun buildWatermarkLinesOutputsCustomSelectedColumnsFromSheet() {
        val loc = LocationState(
            latitudeGcj02 = 31.230416,
            longitudeGcj02 = 121.473701,
            resolvedAddress = "上海市黄浦区人民大道"
        )
        val item = InventoryItem(
            id = "row_1",
            rowIndex = 3,
            originalColumns = listOf("15", "ZC-0088", "MacBook Pro 16寸", "5楼研发区")
        )
        val sheet = InventorySheet(
            id = "sheet_1",
            name = "数码设备",
            headers = listOf("序号", "资产编号", "物品名称", "存放位置"),
            nameCol = 2,
            prefixCol = 0,
            watermarkCols = listOf(0, 2, 3), // 用户自由勾选：序号 + 物品名称 + 存放位置
            items = listOf(item)
        )
        val project = InventoryProject(
            id = "proj_1",
            name = "2026年终盘点",
            operatorName = "张工",
            sheets = listOf(sheet)
        )
        val config = WatermarkConfig(
            currentStatus = InventoryStatus.IN_STOCK,
            remark = "附带原装充电器",
            showCoordinates = true
        )

        val lines = config.buildWatermarkLines(1700000000000L, loc, project, sheet, item, multiShotIndex = 2, multiShotTarget = 5)
        val labels = lines.map { it.label }
        assertTrue(labels.containsAll(listOf("序号", "物品名称", "存放位置", "连拍", "状态", "时间", "地点", "经纬", "盘点人", "备注")))
        assertEquals("15", lines.first { it.label == "序号" }.value)
        assertEquals("MacBook Pro 16寸", lines.first { it.label == "物品名称" }.value)
        assertEquals("5楼研发区", lines.first { it.label == "存放位置" }.value)
        assertEquals("第 2 / 5 张", lines.first { it.label == "连拍" }.value)
        assertEquals("在库", lines.first { it.label == "状态" }.value)
    }

    @Test
    fun specialGroupPhotoExcludesItemColumnsAndStatus() {
        val loc = LocationState(resolvedAddress = "上海市黄浦区人民大道")
        val item = InventoryItem(
            id = "row_1",
            rowIndex = 2,
            originalColumns = listOf("15", "MacBook Pro 16寸", "5楼研发区")
        )
        val sheet = InventorySheet(
            id = "sheet_1",
            name = "数码设备",
            headers = listOf("序号", "物品名称", "存放位置"),
            nameCol = 1,
            prefixCol = 0,
            watermarkCols = listOf(0, 1, 2),
            items = listOf(item)
        )
        val project = InventoryProject(
            id = "proj_1",
            name = "2026年终盘点",
            operatorName = "张工",
            sheets = listOf(sheet)
        )
        val config = WatermarkConfig(
            currentStatus = InventoryStatus.IN_STOCK,
            remark = "研发组盘点结束留念"
        )

        assertEquals(
            "2026年终盘点 · 盘点合影",
            config.effectiveTitle(project, sheet, SpecialPhotoType.GROUP_PHOTO)
        )
        val lines = config.buildWatermarkLines(
            timeMillis = 1700000000000L,
            locationState = loc,
            activeProject = project,
            activeSheet = sheet,
            activeItem = item,
            multiShotIndex = 2,
            multiShotTarget = 5,
            specialType = SpecialPhotoType.GROUP_PHOTO
        )
        val labels = lines.map { it.label }
        assertEquals("盘点合影", lines.first { it.label == "类别" }.value)
        assertTrue(labels.containsAll(listOf("类别", "时间", "地点", "盘点人", "备注")))
        assertTrue("序号" !in labels)
        assertTrue("物品名称" !in labels)
        assertTrue("连拍" !in labels)
        assertTrue("状态" !in labels)
    }

    @Test
    fun specialSurplusItemOutputsSurplusMetadata() {
        val loc = LocationState(resolvedAddress = "上海市黄浦区人民大道")
        val project = InventoryProject(
            id = "proj_1",
            name = "2026年终盘点",
            operatorName = "张工"
        )
        val config = WatermarkConfig(
            currentStatus = InventoryStatus.IN_STOCK,
            remark = "未贴资产标签"
        )

        assertEquals(
            "2026年终盘点 · 表外盘盈",
            config.effectiveTitle(project, null, SpecialPhotoType.SURPLUS_ITEM)
        )
        val lines = config.buildWatermarkLines(
            timeMillis = 1700000000000L,
            locationState = loc,
            activeProject = project,
            specialType = SpecialPhotoType.SURPLUS_ITEM,
            specialLabel = "多余戴尔显示器",
            specialQuantity = "2台"
        )
        assertEquals("表外盘盈", lines.first { it.label == "类型" }.value)
        assertEquals("多余戴尔显示器", lines.first { it.label == "物品" }.value)
        assertEquals("2台", lines.first { it.label == "数量" }.value)
        assertEquals("盘盈", lines.first { it.label == "状态" }.value)
    }
}
