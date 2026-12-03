package io.legado.app.core.annotate

/**
 * 批注折叠窗高度适配状态机：条数 / 行高 / 窗高 / 最小显示条数 → 可见条数、省略条数、窗高与折叠标记，
 * 纯规则内核（零平台依赖，纯 JVM 可测；不读时钟、不持有视图、不 import `android.*` 与
 * `io.legado.app.ui.*`）。
 *
 * 为什么归 core：「一批批注在固定高度的折叠窗里能露出几条、其余几条以省略标记收起、窗高取多少」
 * 是不依赖阅读页、不依赖持久化的纯展示口径；本件只持有不可变模型、封闭结果族与上限常量，
 * 校验与折算的纯函数实现见 [AnnotationFoldHeightFitter]。
 *
 * 〔与既有 annotate 件的分工〕
 * - [AnnotationThread] 管「回复线程树与同作者连发折叠」，折叠键是时间窗；本件折叠键是窗高 / 行高
 *   容量，不重建父子树、不按作者归段。
 * - [AnnotationListGrouper] / [AnnotationListState] 管「整张列表分组、排序与条数上限截断」；本件只在
 *   单个折叠窗内部按高度折算可见条数，不建组、不定序。
 * - [AnnotationMerger] / [AnnotationMergeState] 管「同章相邻 / 重叠区间折成物理段」；本件不碰字符区间，
 *   不做区间相邻判定。
 * 相关件同包、互不引用；本件只读 [AnnotationListState.MAX_ENTRY_COUNT] 作为条数上限锚点，不向既有类
 * 加 API。
 *
 * 〔语义边界 · 六类拒绝态〕
 * 下列输入一律走对应 sealed 拒绝分支，禁 `null`、禁静默降级、禁默认值兜底：
 *  1. 条数 0（无批注可适配）；
 *  2. 行高非正（零或负，单条占高口径非法）；
 *  3. 折叠窗最大高度非正（零或负，窗体口径非法）；
 *  4. 最小显示条数非法：非正、大于总条数，或高度容量装不下最小显示条数；
 *  5. 折算后折叠窗高度为 0（单条行高已超过最大窗高，一行都容不下）；
 *  6. 条数超上限（超过 [MAX_FOLD_INPUT_COUNT]）。
 */
object AnnotationFoldHeightState {

    /**
     * 入窗条数上限：超过此值按脏批量拒绝，不在窗内静默截断。
     *
     * 锚点（W21）：复用 [AnnotationListState.MAX_ENTRY_COUNT] 的既有条数口径
     * （`core/src/main/java/io/legado/app/core/annotate/AnnotationListState.kt:40`）；规格切片未另载
     * 折叠窗条数上限，故不另立第二档上限，避免同包两套截断口径并存。
     */
    const val MAX_FOLD_INPUT_COUNT: Int = AnnotationListState.MAX_ENTRY_COUNT

    /**
     * 折叠窗适配封闭结果：已适配 / 六类拒绝互斥，禁 `null`。
     */
    sealed interface FoldHeightOutcome

    /**
     * 已适配：输入口径合法，窗高与可见条数已按高度容量折算完毕。
     *
     * @param totalCount 输入批注总条数（拒绝态外原样保留）
     * @param visibleCount 窗内可见条数；不超过高度容量，且不小于最小显示条数
     * @param omittedCount 省略条数（被收起、以省略标记提示的条数）；全显时为 0
     * @param windowHeight 折叠窗高度（可见条数 × 单条行高；全显时为总条数 × 行高）
     * @param collapsed 是否折叠：true = 条数超出窗高、部分收起；false = 全部条目可容纳
     */
    data class Fitted(
        val totalCount: Int,
        val visibleCount: Int,
        val omittedCount: Int,
        val windowHeight: Long,
        val collapsed: Boolean,
    ) : FoldHeightOutcome

    /** 拒绝态 1：条数为 0，无对象可适配。 */
    data class RejectedEmptyCount(val reason: String) : FoldHeightOutcome

    /** 拒绝态 2：单条行高非正（零或负）。 */
    data class RejectedRowHeightNonPositive(
        val reason: String,
        val rowHeight: Int,
    ) : FoldHeightOutcome

    /** 拒绝态 3：折叠窗最大高度非正（零或负）。 */
    data class RejectedMaxHeightNonPositive(
        val reason: String,
        val maxHeight: Int,
    ) : FoldHeightOutcome

    /**
     * 拒绝态 4：最小显示条数口径不成立——非正、大于总条数，或高度容量装不下最小显示条数。
     *
     * @param capacity 高度容量（最大窗高 ÷ 单条行高，向下取整）；非容量不足场景为 null
     */
    data class RejectedMinVisibleUnsupported(
        val reason: String,
        val minVisibleCount: Int,
        val totalCount: Int,
        val capacity: Int?,
    ) : FoldHeightOutcome

    /** 拒绝态 5：折算后折叠窗高度为 0——单条行高已超过最大窗高，一行都容不下。 */
    data class RejectedZeroFoldedHeight(
        val reason: String,
        val rowHeight: Int,
        val maxHeight: Int,
    ) : FoldHeightOutcome

    /** 拒绝态 6：条数超上限，不在窗内静默截断。 */
    data class RejectedCountOverflow(
        val reason: String,
        val count: Int,
        val maxCount: Int,
    ) : FoldHeightOutcome
}
