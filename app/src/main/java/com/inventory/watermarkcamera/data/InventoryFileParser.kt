package com.inventory.watermarkcamera.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Xml
import com.inventory.watermarkcamera.model.InventoryItem
import com.inventory.watermarkcamera.model.InventorySheet
import com.inventory.watermarkcamera.model.ParsedFileBundle
import com.inventory.watermarkcamera.model.ParsedTableSection
import com.inventory.watermarkcamera.model.SuggestedMapping
import org.xmlpull.v1.XmlPullParser
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipInputStream

/**
 * 统一盘点表解析器：
 * - Excel (.xlsx)：读取工作簿中的全部非空 Sheet（保留原 Sheet 名与顺序）
 * - CSV：自动识别 UTF-8 / Windows 中文 GBK(GB18030)
 */
object InventoryFileParser {

    fun parseFromUri(context: Context, uri: Uri): ParsedFileBundle {
        val fileName = resolveFileName(context, uri)
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalArgumentException("无法读取所选文件，请重新选择")

        if (bytes.isEmpty()) {
            throw IllegalArgumentException("所选文件为空")
        }

        val lowerName = fileName.lowercase(Locale.ROOT)
        val isZip = bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()
        val isPdfHeader = bytes.size >= 4 &&
            bytes[0] == 0x25.toByte() && bytes[1] == 0x50.toByte() &&
            bytes[2] == 0x44.toByte() && bytes[3] == 0x46.toByte()
        val isLegacyXls = bytes.size >= 4 &&
            bytes[0] == 0xD0.toByte() && bytes[1] == 0xCF.toByte() &&
            bytes[2] == 0x11.toByte() && bytes[3] == 0xE0.toByte()

        if (lowerName.endsWith(".pdf") || isPdfHeader) {
            throw IllegalArgumentException("当前仅支持导入 Excel (.xlsx) 或 CSV 表格，请将文件保存为 .xlsx / .csv 后导入")
        }

        if (isLegacyXls) {
            throw IllegalArgumentException("暂不支持旧版 .xls 格式，请在 Excel/WPS 中另存为 .xlsx 或 .csv 后导入")
        }

        return when {
            lowerName.endsWith(".xlsx") || isZip -> parseXlsxBundle(fileName, bytes)
            else -> parseCsvBundle(fileName, bytes)
        }
    }

    private fun parseCsvBundle(fileName: String, bytes: ByteArray): ParsedFileBundle {
        val rows = normalizeRows(parseCsvBytes(bytes))
        if (rows.isEmpty()) {
            throw IllegalArgumentException("CSV 文件中没有识别到有效数据")
        }
        val title = fileName.substringBeforeLast('.').ifBlank { "CSV盘点表" }
        return ParsedFileBundle(
            fileName = fileName,
            sourceFormat = "CSV",
            sections = listOf(
                ParsedTableSection(
                    id = "csv_0",
                    title = title,
                    rawRows = rows
                )
            )
        )
    }

    fun parseXlsxBundle(fileName: String, bytes: ByteArray): ParsedFileBundle {
        val entries = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                if (!entry.isDirectory) {
                    val name = entry.name.removePrefix("/")
                    if (name == "xl/sharedStrings.xml" ||
                        name == "xl/workbook.xml" ||
                        name == "xl/_rels/workbook.xml.rels" ||
                        name.startsWith("xl/worksheets/")
                    ) {
                        entries[name] = zis.readBytes()
                    }
                }
                entry = zis.nextEntry
            }
        }

        val sharedStrings = entries["xl/sharedStrings.xml"]
            ?.let { parseSharedStrings(ByteArrayInputStream(it)) }
            ?: emptyList()

        val namedSheets = resolveAllSheets(entries)
        val sections = mutableListOf<ParsedTableSection>()

        if (namedSheets.isNotEmpty()) {
            namedSheets.forEachIndexed { idx, (sheetName, sheetPath) ->
                val sheetBytes = entries[sheetPath] ?: return@forEachIndexed
                val rows = normalizeRows(parseWorksheetXml(ByteArrayInputStream(sheetBytes), sharedStrings))
                if (rows.isNotEmpty()) {
                    sections.add(
                        ParsedTableSection(
                            id = "sheet_$idx",
                            title = sheetName.ifBlank { "Sheet${idx + 1}" },
                            rawRows = rows
                        )
                    )
                }
            }
        } else {
            entries.keys
                .filter { it.startsWith("xl/worksheets/sheet") && it.endsWith(".xml") }
                .sorted()
                .forEachIndexed { idx, path ->
                    val sheetBytes = entries[path] ?: return@forEachIndexed
                    val rows = normalizeRows(parseWorksheetXml(ByteArrayInputStream(sheetBytes), sharedStrings))
                    if (rows.isNotEmpty()) {
                        sections.add(
                            ParsedTableSection(
                                id = "sheet_$idx",
                                title = "Sheet${idx + 1}",
                                rawRows = rows
                            )
                        )
                    }
                }
        }

        if (sections.isEmpty()) {
            throw IllegalArgumentException("Excel 文件的所有工作表均为空，未识别到有效物品行")
        }

        return ParsedFileBundle(
            fileName = fileName,
            sourceFormat = "Excel (${sections.size}个Sheet)",
            sections = sections
        )
    }

    /**
     * 智能识别表头行、起始数据行、主物品名列、定位列（序号/编号）和默认水印列。
     * 能自动跳过第 1 行“XX公司2026年度资产盘点表”这类单格大标题！
     */
    fun suggestMapping(rawRows: List<List<String>>): SuggestedMapping {
        if (rawRows.isEmpty()) {
            return SuggestedMapping(0, 1, 0, -1, -1, listOf(0))
        }
        val colCount = rawRows.maxOf { it.size }.coerceAtLeast(1)

        // 在前 6 行中寻找最像表头的一行
        var detectedHeaderIdx = -1
        val scanLimit = minOf(rawRows.size, 6)
        for (r in 0 until scanLimit) {
            if (isHeaderLikeRow(rawRows[r])) {
                detectedHeaderIdx = r
                break
            }
        }

        val headerRow1Based = if (detectedHeaderIdx >= 0) detectedHeaderIdx + 1 else 0
        val startDataRow1Based = when {
            detectedHeaderIdx >= 0 && detectedHeaderIdx + 1 < rawRows.size -> detectedHeaderIdx + 2
            rawRows.size > 1 && rawRows[0].count { it.isNotBlank() } == 1 &&
                rawRows[1].count { it.isNotBlank() } >= 2 -> 2
            else -> 1
        }

        val referenceRow = if (detectedHeaderIdx >= 0) rawRows[detectedHeaderIdx] else rawRows.first()

        val nameKeywords = listOf("物品", "资产名称", "名称", "品名", "设备", "商品", "货品", "型号名称", "name", "item", "asset", "product")
        val prefixKeywords = listOf("序号", "编号", "编码", "资产号", "条码", "序列号", "sn", "code", "no", "id")
        val extraKeywords = listOf("规格", "型号", "配置", "位置", "地点", "存放", "部门", "使用人", "责任人", "房间", "spec", "model", "location")

        fun findCol(keywords: List<String>, exclude: Set<Int> = emptySet()): Int {
            for (i in 0 until colCount) {
                if (i in exclude) continue
                val cell = referenceRow.getOrElse(i) { "" }.lowercase(Locale.ROOT)
                if (keywords.any { cell.contains(it) }) return i
            }
            return -1
        }

        val detectedName = if (detectedHeaderIdx >= 0) findCol(nameKeywords) else -1
        val detectedPrefix = if (detectedHeaderIdx >= 0) findCol(prefixKeywords, setOf(detectedName)) else -1
        val detectedQty = if (detectedHeaderIdx >= 0) {
            detectQuantityColumn(referenceRow, setOf(detectedName, detectedPrefix))
        } else {
            -1
        }
        val detectedExtra = if (detectedHeaderIdx >= 0) {
            findCol(extraKeywords, setOf(detectedName, detectedPrefix, detectedQty))
        } else {
            -1
        }

        val nameCol = when {
            detectedName >= 0 -> detectedName
            colCount == 1 -> 0
            detectedPrefix == 0 && colCount >= 2 -> 1
            else -> 0
        }

        val defaultWatermarkCols = buildList {
            if (detectedPrefix >= 0) add(detectedPrefix)
            add(nameCol)
            if (detectedQty >= 0) add(detectedQty)
            if (detectedExtra >= 0) add(detectedExtra)
        }.distinct()

        return SuggestedMapping(
            headerRow1Based = headerRow1Based,
            startDataRow1Based = startDataRow1Based,
            nameCol = nameCol.coerceIn(0, (colCount - 1).coerceAtLeast(0)),
            prefixCol = detectedPrefix.coerceIn(-1, colCount - 1),
            quantityCol = detectedQty.coerceIn(-1, colCount - 1),
            watermarkCols = defaultWatermarkCols.ifEmpty { listOf(nameCol) }
        )
    }

    fun detectQuantityColumn(headers: List<String>, exclude: Set<Int> = emptySet()): Int {
        val qtyKeywords = listOf(
            "数量", "总数", "账面数", "盘点数", "实盘数",
            "台数", "件数", "个数", "套数", "qty", "quantity", "count"
        )
        val rejectKeywords = listOf("单价", "金额", "总价", "编号", "序号")
        for (i in headers.indices) {
            if (i in exclude) continue
            val cell = headers[i].trim().lowercase(Locale.ROOT)
            if (cell.isEmpty()) continue
            if (rejectKeywords.any { cell.contains(it) }) continue
            if (qtyKeywords.any { cell.contains(it) }) return i
        }
        return -1
    }

    private fun isHeaderLikeRow(row: List<String>): Boolean {
        val nonBlank = row.count { it.isNotBlank() }
        if (nonBlank == 0) return false
        val keywords = listOf(
            "序号", "编号", "编码", "资产", "物品", "名称", "品名", "设备",
            "规格", "型号", "数量", "位置", "地点", "存放", "部门", "使用人",
            "责任人", "状态", "备注", "name", "item", "code", "id", "location"
        )
        val hits = row.count { cell ->
            val l = cell.trim().lowercase(Locale.ROOT)
            l.isNotEmpty() && l.length <= 18 && keywords.any { l.contains(it) }
        }
        return (nonBlank >= 2 && hits >= 2) || (nonBlank == 1 && hits == 1 && row.first { it.isNotBlank() }.length <= 10)
    }

    fun createInventorySheet(
        sectionTitle: String,
        sourceFileName: String,
        rawRows: List<List<String>>,
        headerRow1Based: Int,
        startDataRow1Based: Int,
        nameCol: Int,
        nameCols: List<Int> = listOf(nameCol),
        prefixCol: Int,
        quantityCol: Int = -1,
        watermarkCols: List<Int>
    ): InventorySheet {
        val normalized = normalizeRows(rawRows)
        if (normalized.isEmpty()) {
            throw IllegalArgumentException("工作表「$sectionTitle」没有有效数据")
        }
        val colCount = normalized.first().size
        val safeNameCol = nameCol.coerceIn(0, (colCount - 1).coerceAtLeast(0))
        val safeNameCols = nameCols.filter { it in 0 until colCount }.distinct()
            .ifEmpty { listOf(safeNameCol) }
        val safePrefixCol = if (prefixCol in 0 until colCount) prefixCol else -1
        val safeQuantityCol = if (quantityCol in 0 until colCount) quantityCol else -1
        val safeWatermarkCols = watermarkCols.filter { it in 0 until colCount }.distinct()
            .ifEmpty { listOf(safeNameCols.first()) }

        val headers = if (headerRow1Based in 1..normalized.size) {
            normalized[headerRow1Based - 1].mapIndexed { idx, h ->
                h.trim().ifEmpty { "列${idx + 1}" }
            }
        } else {
            (0 until colCount).map { idx -> "列${idx + 1}" }
        }

        val startIdx = (startDataRow1Based - 1).coerceIn(0, normalized.size)
        val items = mutableListOf<InventoryItem>()
        for (i in startIdx until normalized.size) {
            if (headerRow1Based >= 1 && i == headerRow1Based - 1) continue
            val row = normalized[i]
            val hasPrimary = safeNameCols.any { row.getOrElse(it) { "" }.isNotBlank() } ||
                (safePrefixCol >= 0 && row.getOrElse(safePrefixCol) { "" }.isNotBlank()) ||
                safeWatermarkCols.any { row.getOrElse(it) { "" }.isNotBlank() }
            if (!hasPrimary) continue

            items.add(
                InventoryItem(
                    id = UUID.randomUUID().toString(),
                    rowIndex = i + 1,
                    originalColumns = row
                )
            )
        }

        if (items.isEmpty()) {
            throw IllegalArgumentException("「$sectionTitle」从第 ${startDataRow1Based} 行起没有识别到有效物品行，请检查起始行设置")
        }

        return InventorySheet(
            id = UUID.randomUUID().toString(),
            name = sectionTitle.trim().ifBlank { "盘点表" },
            sourceFileName = sourceFileName,
            headers = headers,
            nameCol = safeNameCols.first(),
            nameCols = safeNameCols,
            prefixCol = safePrefixCol,
            quantityCol = safeQuantityCol,
            watermarkCols = safeWatermarkCols,
            items = items
        )
    }

    fun parseCsvBytes(bytes: ByteArray): List<List<String>> {
        val text = decodeTextSmart(bytes)
        return parseCsvText(text)
    }

    fun parseCsvText(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        val cleanText = text.removePrefix("\uFEFF")

        while (i < cleanText.length) {
            val c = cleanText[i]
            when {
                inQuotes -> {
                    if (c == '"') {
                        if (i + 1 < cleanText.length && cleanText[i + 1] == '"') {
                            field.append('"')
                            i++
                        } else {
                            inQuotes = false
                        }
                    } else {
                        field.append(c)
                    }
                }
                c == '"' -> inQuotes = true
                c == ',' || c == '\t' -> {
                    currentRow.add(field.toString().trim())
                    field.setLength(0)
                }
                c == '\r' -> {
                    if (i + 1 < cleanText.length && cleanText[i + 1] == '\n') i++
                    currentRow.add(field.toString().trim())
                    field.setLength(0)
                    if (currentRow.any { it.isNotEmpty() }) {
                        rows.add(currentRow.toList())
                    }
                    currentRow.clear()
                }
                c == '\n' -> {
                    currentRow.add(field.toString().trim())
                    field.setLength(0)
                    if (currentRow.any { it.isNotEmpty() }) {
                        rows.add(currentRow.toList())
                    }
                    currentRow.clear()
                }
                else -> field.append(c)
            }
            i++
        }

        if (field.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(field.toString().trim())
            if (currentRow.any { it.isNotEmpty() }) {
                rows.add(currentRow.toList())
            }
        }
        return rows
    }

    private fun resolveAllSheets(entries: Map<String, ByteArray>): List<Pair<String, String>> {
        val wbBytes = entries["xl/workbook.xml"] ?: return emptyList()
        val relsBytes = entries["xl/_rels/workbook.xml.rels"] ?: return emptyList()

        val relMap = mutableMapOf<String, String>()
        try {
            val parser = Xml.newPullParser()
            parser.setInput(ByteArrayInputStream(relsBytes), "UTF-8")
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && parser.name == "Relationship") {
                    val id = parser.getAttributeValue(null, "Id")
                    val target = parser.getAttributeValue(null, "Target")
                    if (!id.isNullOrBlank() && !target.isNullOrBlank()) {
                        val clean = target.replace('\\', '/')
                            .removePrefix("/")
                            .removePrefix("../")
                            .removePrefix("./")
                        relMap[id] = if (clean.startsWith("xl/")) clean else "xl/$clean"
                    }
                }
                event = parser.next()
            }
        } catch (_: Exception) {
            return emptyList()
        }

        val result = mutableListOf<Pair<String, String>>()
        try {
            val parser = Xml.newPullParser()
            parser.setInput(ByteArrayInputStream(wbBytes), "UTF-8")
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && parser.name == "sheet") {
                    val sheetName = parser.getAttributeValue(null, "name").orEmpty()
                    var relId: String? = null
                    for (i in 0 until parser.attributeCount) {
                        val attrName = parser.getAttributeName(i)
                        if (attrName == "id" || attrName.endsWith(":id")) {
                            relId = parser.getAttributeValue(i)
                            break
                        }
                    }
                    val targetPath = relId?.let { relMap[it] }
                    if (targetPath != null) {
                        result.add(sheetName to targetPath)
                    }
                }
                event = parser.next()
            }
        } catch (_: Exception) {
            return emptyList()
        }
        return result
    }

    private fun parseSharedStrings(input: InputStream): List<String> {
        val list = mutableListOf<String>()
        val parser = Xml.newPullParser()
        parser.setInput(input, "UTF-8")
        var inSi = false
        val buffer = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "si" -> {
                            inSi = true
                            buffer.setLength(0)
                        }
                        "t" -> if (inSi) buffer.append(parser.nextText())
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (parser.name == "si") {
                        list.add(buffer.toString())
                        inSi = false
                    }
                }
            }
            event = parser.next()
        }
        return list
    }

    private fun parseWorksheetXml(
        input: InputStream,
        sharedStrings: List<String>
    ): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val parser = Xml.newPullParser()
        parser.setInput(input, "UTF-8")

        var currentRow = mutableMapOf<Int, String>()
        var inRow = false
        var currentColIndex = -1
        var currentCellType: String? = null
        var inlineBuilder = StringBuilder()
        var inInlineStr = false

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (parser.name) {
                        "row" -> {
                            inRow = true
                            currentRow = mutableMapOf()
                            currentColIndex = -1
                        }
                        "c" -> if (inRow) {
                            val ref = parser.getAttributeValue(null, "r")
                            currentColIndex = if (!ref.isNullOrBlank()) {
                                columnLettersToIndex(ref)
                            } else {
                                currentColIndex + 1
                            }
                            currentCellType = parser.getAttributeValue(null, "t")
                            inInlineStr = false
                            inlineBuilder = StringBuilder()
                        }
                        "is" -> if (inRow) {
                            inInlineStr = true
                            inlineBuilder.setLength(0)
                        }
                        "t" -> if (inRow && inInlineStr) inlineBuilder.append(parser.nextText())
                        "v" -> if (inRow && currentColIndex >= 0) {
                            val rawVal = parser.nextText().trim()
                            val value = when (currentCellType) {
                                "s" -> rawVal.toIntOrNull()?.let { sharedStrings.getOrElse(it) { "" } } ?: ""
                                "b" -> if (rawVal == "1") "TRUE" else "FALSE"
                                else -> formatNumericString(rawVal)
                            }
                            if (value.isNotBlank()) currentRow[currentColIndex] = value.trim()
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (parser.name) {
                        "is" -> if (inRow && currentColIndex >= 0) {
                            val v = inlineBuilder.toString().trim()
                            if (v.isNotEmpty()) currentRow[currentColIndex] = v
                            inInlineStr = false
                        }
                        "row" -> if (inRow) {
                            if (currentRow.isNotEmpty()) {
                                val maxCol = currentRow.keys.maxOrNull() ?: 0
                                val rowList = (0..maxCol).map { col -> currentRow[col].orEmpty() }
                                if (rowList.any { it.isNotBlank() }) rows.add(rowList)
                            }
                            inRow = false
                        }
                    }
                }
            }
            event = parser.next()
        }
        return rows
    }

    internal fun columnLettersToIndex(cellRef: String): Int {
        var result = 0
        for (ch in cellRef) {
            if (ch in 'A'..'Z') {
                result = result * 26 + (ch - 'A' + 1)
            } else if (ch in 'a'..'z') {
                result = result * 26 + (ch - 'a' + 1)
            } else {
                break
            }
        }
        return (result - 1).coerceAtLeast(0)
    }

    private fun formatNumericString(raw: String): String {
        if (raw.endsWith(".0") && raw.length <= 14) return raw.removeSuffix(".0")
        return raw
    }

    private fun decodeTextSmart(bytes: ByteArray): String {
        val hasUtf8Bom = bytes.size >= 3 &&
            bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()
        if (hasUtf8Bom) return String(bytes, Charsets.UTF_8).removePrefix("\uFEFF")
        return try {
            val decoder = Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            decoder.decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: Exception) {
            val gbk = try {
                Charset.forName("GB18030")
            } catch (_: Exception) {
                Charsets.UTF_8
            }
            String(bytes, gbk)
        }
    }

    private fun normalizeRows(rows: List<List<String>>): List<List<String>> {
        val nonEmpty = rows.filter { row -> row.any { it.isNotBlank() } }
        if (nonEmpty.isEmpty()) return emptyList()
        val maxCols = nonEmpty.maxOf { it.size }.coerceAtMost(32)
        return nonEmpty.map { row ->
            (0 until maxCols).map { idx -> row.getOrElse(idx) { "" }.trim() }
        }
    }

    private fun resolveFileName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val name = cursor.getString(idx)
                        if (!name.isNullOrBlank()) return name
                    }
                }
            }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "盘点表"
    }
}
