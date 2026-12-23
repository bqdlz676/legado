package io.legado.app.core.exportlayout.folio

/** 页码对齐方向：奇偶页可分别设向，模拟书籍翻版时页码靠外侧。 */
enum class FolioAlign { Left, Center, Right }

/** 版面所属侧别：首页 / 奇数页 / 偶数页。 */
enum class FolioSide { First, Odd, Even }

/**
 * 导出版式·页眉页脚规格。
 *
 * 为什么对齐按奇偶分列：书籍翻版中奇数页页码靠右、偶数页靠左（外侧对齐）；
 * 本层只存口径，渲染层按此落位。
 *
 * @property totalPages 总页数；0 视为空文档，负数判非法。
 * @property showHeader 是否输出页眉；false 时整本只留页脚。
 * @property firstPageNoHeader 首页免页眉（扉页 / 书名页惯例）。
 * @property oddAlign 奇数页页码对齐。
 * @property evenAlign 偶数页页码对齐。
 */
data class FolioSpec(
    val totalPages: Int,
    val showHeader: Boolean,
    val firstPageNoHeader: Boolean,
    val oddAlign: FolioAlign,
    val evenAlign: FolioAlign,
) {
    init {
        // 判据：总页数不能为负；0 是合法空文档，由合成器落 EmptyDocument 留痕。
        require(totalPages >= 0) { "总页数不能为负" }
    }
}
