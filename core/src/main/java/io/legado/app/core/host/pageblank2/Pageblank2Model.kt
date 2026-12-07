package io.legado.app.core.host.pageblank2

/** 翻页空态包模型：纯 JVM 纯数据，本包独立声明归类、四态与常量，不引用其他 host 包。 */

/** 进度合法下界。 */
const val BLANK_PROGRESS_MIN: Int = 0

/** 进度合法上界。 */
const val BLANK_PROGRESS_MAX: Int = 1000

/** 窄页宽下界：页宽小于此值落 Degraded。 */
const val BLANK_NARROW_WIDTH: Int = 48

/** 空态归类标记：READY 常规；WIDTH_ZERO 页宽为零；PROGRESS_RANGE 进度越界；
 *  MUTED_NO_SOURCE 静音且无声源；NARROW 页宽过窄；INVALID 参数非法。 */
enum class BlankKind {
    READY,
    WIDTH_ZERO,
    PROGRESS_RANGE,
    MUTED_NO_SOURCE,
    NARROW,
    INVALID,
}

/**
 * 宿主显式四态结果：[Ready] 常规可翻；[Degraded] 页宽过窄降级；
 * [Empty] 三类空态之一；[Failed] 尺寸非法。
 */
sealed interface BlankResult {

    /** 输入全部合法：常规提示文案键与建议动作。 */
    data class Ready(
        val messageKey: String,
        val suggestion: String,
    ) : BlankResult

    /** 降级可用：归类标记、文案键与建议动作。 */
    data class Degraded(
        val kind: BlankKind,
        val messageKey: String,
        val suggestion: String,
    ) : BlankResult

    /** 空态：归类标记、文案键与建议动作，供壳层展示空态界面。 */
    data class Empty(
        val kind: BlankKind,
        val messageKey: String,
        val suggestion: String,
    ) : BlankResult

    /** 尺寸非法：携带错误码与文案键。 */
    data class Failed(
        val code: Int,
        val reasonKey: String,
    ) : BlankResult
}
