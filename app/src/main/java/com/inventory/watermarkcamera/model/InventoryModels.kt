package com.inventory.watermarkcamera.model

enum class InventoryStatus(val label: String, val colorArgb: Long) {
    IN_STOCK("在库", 0xFF00B42AL),
    MISSING("盘亏", 0xFFF53F3FL),
    SURPLUS("盘盈", 0xFF9E5CF6L),
    DAMAGED("异常破损", 0xFFFF7D00L),
    MISMATCH("位置不符", 0xFFE5A100L),
    PENDING_CHECK("待复核", 0xFF165DFFL)
}

/**
 * 项目内的非表内专项拍照类型（表外盘盈、盘点合影、环境全景、签字单据、其他留证照片）
 */
enum class SpecialPhotoType(val label: String, val folderName: String) {
    SURPLUS_ITEM("表外盘盈", "表外盘盈"),
    GROUP_PHOTO("盘点合影", "盘点合影"),
    ENVIRONMENT("环境全景", "环境全景"),
    SIGN_SHEET("签字单据", "签字单据"),
    OTHER("其他照片", "其他照片")
}

data class InventoryItem(
    val id: String,
    val rowIndex: Int, // 原表中的 1-based 行号
    val originalColumns: List<String> = emptyList(),
    val counted: Boolean = false,
    val status: InventoryStatus? = null,
    val countedTimeMillis: Long? = null,
    val countedAddress: String = "",
    val countedRemark: String = "",
    val photoFileNames: List<String> = emptyList()
) {
    val photoCount: Int get() = photoFileNames.size

    /**
     * 只要拍过照（photoFileNames 非空）或手动勾销过（如免拍记盘亏），即判定为已盘。
     */
    val isEffectivelyCounted: Boolean get() = counted || photoFileNames.isNotEmpty()

    fun cellAt(colIndex: Int): String {
        if (colIndex < 0 || colIndex >= originalColumns.size) return ""
        return originalColumns[colIndex].trim()
    }

    fun joinedNameText(nameCols: List<Int>): String {
        val parts = nameCols.distinct()
            .map { cellAt(it) }
            .filter { it.isNotEmpty() }
            .distinct()
        return if (parts.isNotEmpty()) {
            parts.joinToString(" · ")
        } else {
            originalColumns.firstOrNull { it.isNotBlank() }?.trim().orEmpty()
        }
    }

    fun displayLabel(nameCols: List<Int>, prefixCol: Int): String {
        val prefix = cellAt(prefixCol)
        val effectiveCols = if (prefixCol >= 0 && nameCols.size > 1) {
            nameCols.filterNot { it == prefixCol }.ifEmpty { nameCols }
        } else {
            nameCols
        }
        val name = joinedNameText(effectiveCols)
        return when {
            prefix.isNotEmpty() && name.isNotEmpty() &&
                !(prefix.length >= 3 && name.contains(prefix)) -> "[$prefix] $name"
            name.isNotEmpty() -> name
            prefix.isNotEmpty() -> prefix
            else -> "第${rowIndex}行"
        }
    }

    fun displayLabel(nameCol: Int, prefixCol: Int): String = displayLabel(listOf(nameCol), prefixCol)

    fun displayLabel(sheet: InventorySheet): String = displayLabel(sheet.effectiveNameCols, sheet.prefixCol)

    fun watermarkFieldPairs(
        headers: List<String>,
        watermarkCols: List<Int>
    ): List<Pair<String, String>> {
        return watermarkCols.distinct().mapNotNull { colIdx ->
            val value = cellAt(colIdx)
            if (value.isEmpty()) return@mapNotNull null
            val header = headers.getOrElse(colIdx) { "列${colIdx + 1}" }.trim()
                .ifEmpty { "列${colIdx + 1}" }
            header to value
        }
    }

    /**
     * 解析数量列的目标张数（兼容 "5"、"5.0"、"5台"、"3个" 等格式）；未配置或 <=1 时返回 1。
     */
    fun expectedQuantity(quantityCol: Int): Int {
        val raw = cellAt(quantityCol)
        if (raw.isEmpty()) return 1
        val match = QUANTITY_REGEX.matchEntire(raw) ?: return 1
        val num = match.groupValues.getOrNull(1)?.toIntOrNull() ?: return 1
        return if (num in 2..999) num else 1
    }

    companion object {
        private val QUANTITY_REGEX = Regex("^\\s*(\\d+)(?:\\.0+)?\\s*([^\\d.\\-/]*)?$")
    }
}

data class InventorySheet(
    val id: String,
    val name: String,
    val sourceFileName: String = "",
    val headers: List<String>,
    val nameCol: Int = 0,
    val nameCols: List<Int> = listOf(nameCol),
    val prefixCol: Int = -1,
    val quantityCol: Int = -1,
    val watermarkCols: List<Int> = listOf(0),
    val items: List<InventoryItem>,
    val importedAtMillis: Long = System.currentTimeMillis()
) {
    val effectiveNameCols: List<Int> get() = nameCols.ifEmpty { listOf(nameCol) }
    val totalCount: Int get() = items.size
    val countedCount: Int get() = items.count { it.isEffectivelyCounted }
    val uncountedCount: Int get() = items.count { !it.isEffectivelyCounted }
    val inStockCount: Int get() = items.count { it.isEffectivelyCounted && it.status == InventoryStatus.IN_STOCK }
    val missingCount: Int get() = items.count { it.isEffectivelyCounted && it.status == InventoryStatus.MISSING }
    val surplusCount: Int get() = items.count { it.isEffectivelyCounted && it.status == InventoryStatus.SURPLUS }
}

data class SurplusRecord(
    val id: String,
    val itemName: String,
    val quantity: String = "1",
    val remark: String = "",
    val address: String = "",
    val timestampMillis: Long = System.currentTimeMillis(),
    val photoFileNames: List<String> = emptyList()
)

data class ProjectPhotoRecord(
    val id: String,
    val uriString: String,
    val fileName: String,
    val sheetId: String? = null,
    val sheetName: String = "",
    val itemId: String? = null,
    val itemLabel: String = "",
    val status: InventoryStatus? = null,
    val specialType: SpecialPhotoType? = null,
    val timestampMillis: Long = System.currentTimeMillis(),
    val address: String = "",
    val remark: String = ""
)

data class InventoryProject(
    val id: String,
    val name: String,
    val operatorName: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val sheets: List<InventorySheet> = emptyList(),
    val surplusRecords: List<SurplusRecord> = emptyList(),
    val photos: List<ProjectPhotoRecord> = emptyList()
) {
    val totalItems: Int get() = sheets.sumOf { it.totalCount }
    val countedItems: Int get() = sheets.sumOf { it.countedCount }
    val uncountedItems: Int get() = sheets.sumOf { it.uncountedCount }
    val inStockItems: Int get() = sheets.sumOf { it.inStockCount }
    val missingItems: Int get() = sheets.sumOf { it.missingCount }
    val surplusItems: Int get() = sheets.sumOf { it.surplusCount } + surplusRecords.size
    val specialPhotoCount: Int get() = photos.count { it.specialType != null && it.specialType != SpecialPhotoType.SURPLUS_ITEM }
    val photoCount: Int get() = photos.size
}

/**
 * 解析后的单个工作表（Sheet）
 */
data class ParsedTableSection(
    val id: String,
    val title: String,
    val rawRows: List<List<String>>
)

/**
 * 解析整个文件（Excel 多 Sheet / CSV）的中间结果
 */
data class ParsedFileBundle(
    val fileName: String,
    val sourceFormat: String,
    val sections: List<ParsedTableSection>
)

data class SuggestedMapping(
    val headerRow1Based: Int, // 0 表示无表头，>=1 表示第 N 行是表头
    val startDataRow1Based: Int, // >=1，从第 N 行开始为物品数据
    val nameCol: Int,
    val prefixCol: Int,
    val quantityCol: Int,
    val watermarkCols: List<Int>
)

/**
 * 单张工作表的最终导入计划（允许同一次导入的多张 Sheet 各自拥有独立的表头行与列配置）
 */
data class SectionImportPlan(
    val section: ParsedTableSection,
    val headerRow1Based: Int,
    val startDataRow1Based: Int,
    val nameCols: List<Int>,
    val prefixCol: Int,
    val quantityCol: Int,
    val watermarkCols: List<Int>
)
