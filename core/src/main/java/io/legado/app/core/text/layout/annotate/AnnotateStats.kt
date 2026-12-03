package io.legado.app.core.text.layout.annotate

/**
 * 批注链路运行统计：批注总数、各样式计数、被切块数、叠标次数、顺延次数。
 *
 * 〔记账口径〕计数与实现分离：划线、色带、引出线三处分散落位，集中由本件收口，
 * 避免各模块自报口径漂移；对外只暴露只读快照，调试回执不得就地改计数。
 * 〔空批注口径〕空区间不产几何，也不计入批注总数与样式计数，避免误触抬高中间口径。
 */
class AnnotateStats {

    private var _annotationCount = 0
    private val _byStyle = mutableMapOf<AnnotateStyle, Int>()
    private var _sliceCount = 0
    private var _stackedCount = 0
    private var _pushedCount = 0

    /** 成型批注条数（空区间不计）。 */
    val annotationCount: Int get() = _annotationCount

    /** 高亮色带切块总数（跨行按行切块后逐块记账）。 */
    val sliceCount: Int get() = _sliceCount

    /** 被标 stacked 的切块次数。 */
    val stackedCount: Int get() = _stackedCount

    /** 被顺延到下一空槽的引出线次数。 */
    val pushedCount: Int get() = _pushedCount

    /** 记录一条成型批注；空批注直接返回，不计总数与样式。 */
    fun recordAnnotation(annotation: Annotation) {
        if (annotation.isEmpty) return
        _annotationCount += 1
        _byStyle[annotation.style] = (_byStyle[annotation.style] ?: 0) + 1
    }

    /** 记录一个高亮切块；叠标切块同时累加 stacked 次数。 */
    fun recordSlice(stacked: Boolean) {
        _sliceCount += 1
        if (stacked) _stackedCount += 1
    }

    /** 记录一条引出线落位；顺延槽位累加 pushed 次数。 */
    fun recordLeader(route: LeaderRoute) {
        if (route.pushed) _pushedCount += 1
    }

    /** 某样式已记条数；未出现过为 0。 */
    fun countOf(style: AnnotateStyle): Int = _byStyle[style] ?: 0

    /** 只读快照，供回执 / 调试导出，各口径逐项对齐本类计数。 */
    fun snapshot(): AnnotateStatsSnapshot =
        AnnotateStatsSnapshot(
            annotationCount = _annotationCount,
            byStyle = _byStyle.toMap(),
            sliceCount = _sliceCount,
            stackedCount = _stackedCount,
            pushedCount = _pushedCount,
        )
}

/**
 * 只读统计快照：五个口径与 [AnnotateStats] 一一对应。
 *
 * @property annotationCount 成型批注条数。
 * @property byStyle 各样式条数；未出现样式不在表内，取 0 用 [countOf] 口径。
 * @property sliceCount 高亮切块总数。
 * @property stackedCount 叠标切块次数。
 * @property pushedCount 引出线顺延次数。
 */
data class AnnotateStatsSnapshot(
    val annotationCount: Int,
    val byStyle: Map<AnnotateStyle, Int>,
    val sliceCount: Int,
    val stackedCount: Int,
    val pushedCount: Int,
) {

    /** 快照内某样式条数；未出现为 0。 */
    fun countOf(style: AnnotateStyle): Int = byStyle[style] ?: 0
}
