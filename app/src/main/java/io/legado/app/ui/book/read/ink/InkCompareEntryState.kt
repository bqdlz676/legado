package io.legado.app.ui.book.read.ink

/**
 * 对照阅读入口壳层就绪态（patch218 最小落点；overlay 未建，置灰不冒充可达）。
 *
 * 基线判定（见行为规格 S2.1）：
 *  - 对齐内核已在计算层就绪：`core/compute/DualColumnSync.kt` `alignComparative` /
 *    `BookProgress` / `DualColumnResult` 四态；
 *  - ink 面缺第二书选择装载、双列并排 overlay 宿主、双向翻页 / 滚动同步通道、半屏入口装配。
 *
 * 本件不预造第二书身份 / 进度字段：overlay 批次落地时，两侧 `BookProgress` 由两侧
 * `ReadBook` 进度派生后喂给既有对齐内核。
 */
object InkCompareEntryState {

    /** 对照双列 overlay 是否已在 ink 面建成；`false` = 入口置灰。 */
    const val AVAILABLE: Boolean = false

    /** 待补依赖清单：overlay 批次逐项落地后清空对应项。 */
    val pendingDependencies: List<String> = listOf(
        "第二书选择与装载通道",
        "双列并排 overlay 渲染宿主",
        "双向翻页 / 滚动同步通道",
        "D20 半屏「对照」入口装配",
    )

    /** 入口是否可进入；恒为 `false` 直至 overlay 建成。 */
    val available: Boolean get() = AVAILABLE

    /** 入口条目文案。 */
    val entryLabel: String get() = "对照阅读"

    /** 置灰说明文案：成因 + 待补方向，可直接上屏。 */
    val disabledCopy: String
        get() = "对照双列阅读尚未接入：对齐内核已在计算层就绪，并排面板与同步通道待后续批次；当前置灰不可进入。"

    /** 待补依赖清单快照（不缓存第二书进度 / 身份）。 */
    fun describePending(): List<String> = pendingDependencies
}
