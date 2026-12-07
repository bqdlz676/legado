package io.legado.app.core.host.sigmark

/**
 * 印刷折标·帖号档位包：帖号与每帖页数折算折标位，纯 JVM 纯整数，本包独立声明，不引用其他 host 包。
 */

/**
 * 16 页阶梯整数档描述。
 *
 * @property step 档序，从 1 起。
 * @property lower 档内每帖页数下界（闭区间）。
 * @property upper 档内每帖页数上界（闭区间）。
 * @property name 档位名。
 */
data class MarkTier(
    val step: Int,
    val lower: Int,
    val upper: Int,
    val name: String,
)

/**
 * 折标装配结果（全部整数，禁 null）。
 *
 * @property sigNo 帖号，从 1 起。
 * @property pagesPerSig 每帖页数。
 * @property pagesBefore 本帖之前累计页数。
 * @property markSlot 折标位，按 16 页阶梯取整档。
 * @property tier 每帖页数所处的 16 页阶梯档。
 * @property remarkNeeded 帖号 >32 时需重标。
 */
data class MarkResult(
    val sigNo: Int,
    val pagesPerSig: Int,
    val pagesBefore: Int,
    val markSlot: Int,
    val tier: MarkTier,
    val remarkNeeded: Boolean,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [SigmarkHost]。 */
sealed interface SigMarkEvent {

    /** 按帖号与每帖页数折算折标位；非法入参落 Failed，帖号或页数为 0 落 Empty。 */
    data class Layout(
        val sigNo: Int,
        val pagesPerSig: Int,
        val nowMs: Long,
    ) : SigMarkEvent

    /** 复位：清空折标结果（累计统计不清零）。 */
    data object Reset : SigMarkEvent
}

/** 收口标记：READY 正常；REMARK 需重标；SIG_ZERO 帖号为零；PAGES_ZERO 每帖页数为零；INVALID 入参非法。 */
enum class SigMarkMark {
    READY,
    REMARK,
    SIG_ZERO,
    PAGES_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 折标正常；Degraded 需重标；Empty 帖号或页数为零；Failed 入参非法。 */
sealed interface SigMarkStage {

    data object Ready : SigMarkStage

    data object Degraded : SigMarkStage

    data object Empty : SigMarkStage

    data object Failed : SigMarkStage
}
