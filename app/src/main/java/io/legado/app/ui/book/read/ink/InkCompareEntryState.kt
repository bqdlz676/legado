package io.legado.app.ui.book.read.ink

/**
 * 对照阅读入口壳层就绪态（COMPARE-OVERLAY 批次）。
 *
 * 基线判定（见行为规格 S2.1 :68–:70）：
 *  - 对齐内核已在计算层就绪：`core/compute/DualColumnSync.kt` `alignComparative` /
 *    `BookProgress` / `DualColumnResult` 四态；
 *  - ink 面已落地第二书选择装载通道、双列并排 overlay 宿主、左右独立翻页 / 滚动状态机、
 *    D20 半屏「对照」入口装配，入口置灰解除。
 *
 * 本件不缓存第二书身份 / 进度：两侧 `BookProgress` 由两侧阅读进度派生后喂给对齐内核，
 * 进度回填接线为后续批次（见交付报告未闭合项）。
 */
object InkCompareEntryState {

    /** 对照双列 overlay 已在 ink 面建成；`true` = 入口可进入。 */
    const val AVAILABLE: Boolean = true

    /** 待补依赖清单：本批次四项缺口均已落地，清单为空。 */
    val pendingDependencies: List<String> = emptyList()

    /** 入口是否可进入；随 [AVAILABLE] 开合。 */
    val available: Boolean get() = AVAILABLE

    /** 入口条目文案。 */
    val entryLabel: String get() = "对照阅读"

    /** 说明文案：对照双列模式的一句话交代，可直接上屏。 */
    val disabledCopy: String
        get() = "左右双列并排对照：左列原书墨色正文，右列对照书石青正文，异文句朱砂高亮，长按查看异文。"

    /** 待补依赖清单快照（不缓存第二书进度 / 身份）。 */
    fun describePending(): List<String> = pendingDependencies
}
