package com.inventory.watermarkcamera.data

import com.inventory.watermarkcamera.model.InventoryItem
import com.inventory.watermarkcamera.model.InventorySheet
import com.inventory.watermarkcamera.model.InventoryStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InventoryFileParserTest {

    @Test
    fun detectsBannerTitleAndSuggestsHeaderAndStartRow() {
        val csv = """
            2026年度固定资产盘点表
            序号,资产编号,物品名称,存放位置
            1,ZC-001,"MacBook Pro, 16寸",5楼研发区
            2,ZC-002,戴尔27寸显示器,5楼会议室
        """.trimIndent()

        val rows = InventoryFileParser.parseCsvText(csv)
        val suggested = InventoryFileParser.suggestMapping(rows)

        assertEquals(2, suggested.headerRow1Based)
        assertEquals(3, suggested.startDataRow1Based)
        assertEquals(2, suggested.nameCol) // 物品名称
        assertEquals(0, suggested.prefixCol) // 序号

        val sheet = InventoryFileParser.createInventorySheet(
            sectionTitle = "数码设备",
            sourceFileName = "2026盘点.xlsx",
            rawRows = rows,
            headerRow1Based = 2,
            startDataRow1Based = 3,
            nameCol = 2,
            prefixCol = 0,
            watermarkCols = listOf(0, 1, 2, 3)
        )
        assertEquals(2, sheet.totalCount)
        assertEquals("[1] MacBook Pro, 16寸", sheet.items[0].displayLabel(sheet.nameCol, sheet.prefixCol))
        val wmPairs = sheet.items[0].watermarkFieldPairs(sheet.headers, sheet.watermarkCols)
        assertEquals(listOf("序号" to "1", "资产编号" to "ZC-001", "物品名称" to "MacBook Pro, 16寸", "存放位置" to "5楼研发区"), wmPairs)
    }

    @Test
    fun detectsQuantityColumnAndParsesVariousQuantityFormats() {
        val csv = """
            序号,物品名称,数量,存放位置
            1,人体工学椅,5台,5楼办公区
            2,MacBook Pro,1,5楼研发区
            3,会议桌,3.0,大会议室
            4,未知日期,2026-12-29,仓库
        """.trimIndent()

        val rows = InventoryFileParser.parseCsvText(csv)
        val suggested = InventoryFileParser.suggestMapping(rows)
        assertEquals(2, suggested.quantityCol)

        val sheet = InventoryFileParser.createInventorySheet(
            sectionTitle = "办公家具",
            sourceFileName = "test.csv",
            rawRows = rows,
            headerRow1Based = suggested.headerRow1Based,
            startDataRow1Based = suggested.startDataRow1Based,
            nameCol = suggested.nameCol,
            prefixCol = suggested.prefixCol,
            quantityCol = suggested.quantityCol,
            watermarkCols = suggested.watermarkCols
        )

        assertEquals(5, sheet.items[0].expectedQuantity(sheet.quantityCol))
        assertEquals(1, sheet.items[1].expectedQuantity(sheet.quantityCol))
        assertEquals(3, sheet.items[2].expectedQuantity(sheet.quantityCol))
        assertEquals(1, sheet.items[3].expectedQuantity(sheet.quantityCol))
    }

    @Test
    fun convertsExcelColumnLettersToZeroBasedIndex() {
        assertEquals(0, InventoryFileParser.columnLettersToIndex("A1"))
        assertEquals(1, InventoryFileParser.columnLettersToIndex("B12"))
        assertEquals(25, InventoryFileParser.columnLettersToIndex("Z3"))
        assertEquals(26, InventoryFileParser.columnLettersToIndex("AA4"))
    }

    @Test
    fun multiSelectNameColsCombinesColumnsWithLocationPrefix() {
        val csv = """
            序号,物品名称,规格型号,存放位置
            1,MacBook Pro,M3 Max 16寸,5楼研发区
            2,戴尔显示器,U2723QE,5楼会议室
        """.trimIndent()

        val rows = InventoryFileParser.parseCsvText(csv)
        val sheet = InventoryFileParser.createInventorySheet(
            sectionTitle = "设备清单",
            sourceFileName = "test.csv",
            rawRows = rows,
            headerRow1Based = 1,
            startDataRow1Based = 2,
            nameCol = 1,
            nameCols = listOf(1, 2),
            prefixCol = 0,
            watermarkCols = listOf(0, 1, 2, 3)
        )

        assertEquals(listOf(1, 2), sheet.effectiveNameCols)
        assertEquals("[1] MacBook Pro · M3 Max 16寸", sheet.items[0].displayLabel(sheet))
        assertEquals("MacBook Pro · M3 Max 16寸", sheet.items[0].displayLabel(listOf(1, 2), -1))
        // 若名称列同时包含了定位列，自动去重不重复显示
        assertEquals("[1] MacBook Pro · M3 Max 16寸", sheet.items[0].displayLabel(listOf(0, 1, 2), 0))
    }

    @Test
    fun itemWithAnyPhotoIsAlwaysEffectivelyCountedAndTracksPhotoCount() {
        val uncounted = InventoryItem(id = "1", rowIndex = 2, originalColumns = listOf("电脑"))
        val photoTaken = InventoryItem(
            id = "2",
            rowIndex = 3,
            originalColumns = listOf("显示器"),
            counted = false,
            status = InventoryStatus.IN_STOCK,
            photoFileNames = listOf("WM_01.jpg", "WM_02.jpg")
        )
        val missingNoPhoto = InventoryItem(
            id = "3",
            rowIndex = 4,
            originalColumns = listOf("键盘"),
            counted = true,
            status = InventoryStatus.MISSING
        )
        val sheet = InventorySheet(
            id = "s1",
            name = "设备",
            headers = listOf("物品名称"),
            items = listOf(uncounted, photoTaken, missingNoPhoto)
        )

        assertFalse(uncounted.isEffectivelyCounted)
        assertEquals(0, uncounted.photoCount)
        assertTrue(photoTaken.isEffectivelyCounted)
        assertEquals(2, photoTaken.photoCount)
        assertTrue(missingNoPhoto.isEffectivelyCounted)
        assertEquals(0, missingNoPhoto.photoCount)
        assertEquals(2, sheet.countedCount)
        assertEquals(1, sheet.uncountedCount)
    }
}
