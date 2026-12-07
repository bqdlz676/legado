package io.legado.app.core.host.pagefold2

/** 翻页折角包模型：纯 JVM 纯数据，本包独立声明输入、四态与常量，不引用其他 host 包。 */

/** 进度合法区间：拖动进度 0–1000。 */
const val FOLD_PROGRESS_MIN: Int = 0

/** 进度合法区间上界。 */
const val FOLD_PROGRESS_MAX: Int = 1000

/** 触发翻页阈值：进度达到 400 即过半触发。 */
const val FOLD_TRIGGER_THRESHOLD: Int = 400

/**
 * 折角几何输入。
 *
 * @property progress 拖动进度，期望落在 [0, 1000]，越界由宿主夹紧并落 Degraded。
 * @property pageWidth 当前页宽（像素整数）；0 落 Empty，负值落 Failed。
 */
data class FoldInput(
    val progress: Int,
    val pageWidth: Int,
)

/**
 * 宿主显式四态结果：[Ready] 常规折角；[Degraded] 进度越界已夹紧；
 * [Empty] 页宽为零无可折页面；[Failed] 页宽非法。
 */
sealed interface FoldResult {

    /** 输入全部合法，折角坐标、阴影带宽度与触发标记均由整数几何算出。 */
    data class Ready(
        val progress: Int,
        val foldX: Int,
        val foldY: Int,
        val shadowWidth: Int,
        val triggered: Boolean,
    ) : FoldResult

    /** 进度越界被夹紧；保留原始进度与夹紧量，几何按夹紧后进度计算。 */
    data class Degraded(
        val rawProgress: Int,
        val progress: Int,
        val foldX: Int,
        val foldY: Int,
        val shadowWidth: Int,
        val triggered: Boolean,
        val clampedBy: Int,
    ) : FoldResult

    /** 页宽为零：无页面可折，携带文案键由壳层展示空态。 */
    data class Empty(
        val pageWidth: Int,
        val reasonKey: String,
    ) : FoldResult

    /** 页宽为负：尺寸非法，无法给出兜底几何，携带错误码与文案键。 */
    data class Failed(
        val pageWidth: Int,
        val code: Int,
        val reasonKey: String,
    ) : FoldResult
}
