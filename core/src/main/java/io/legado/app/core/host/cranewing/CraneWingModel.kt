package io.legado.app.core.host.cranewing

/**
 * 鹤纹翼展包：翼展与羽数推算每羽间距、羽排覆盖长度，并判断是否需减羽。
 * 纯 JVM 纯整数，本包独立声明，不依赖其他包间符号。
 */

/**
 * 鹤翼测算结果（全部整数，禁 null 兜底）。
 *
 * @property wingspan 翼展（入参原值）。
 * @property featherCount 羽数（入参原值）。
 * @property featherGap 每羽间距（翼展 / 羽数，整数商）。
 * @property coverage 羽排覆盖长度（羽数 × 每羽间距）。
 * @property needReduceFeathers 是否间距过小、需减羽。
 * @property advisedFeathers 建议保留羽数。
 */
data class CraneWingResult(
    val wingspan: Int,
    val featherCount: Int,
    val featherGap: Int,
    val coverage: Int,
    val needReduceFeathers: Boolean,
    val advisedFeathers: Int,
)

/** 事件封闭集合：壳层发动作，测算规则收口在 [CraneWingHost]。 */
sealed interface CraneWingEvent {

    /** 按翼展与羽数测算；负值落 Failed，翼展或羽数为 0 落 Empty。 */
    data class Measure(
        val wingspan: Int,
        val featherCount: Int,
        val nowMs: Long,
    ) : CraneWingEvent

    /** 复位：清空测算结果（累计统计不清零）。 */
    data object Reset : CraneWingEvent
}

/** 收口标记：READY 间距合规；REDUCE 间距过小待减羽；SPAN_ZERO 翼展为零；FEATHER_ZERO 羽数为零；INVALID 入参非法。 */
enum class CraneWingMark {
    READY,
    REDUCE,
    SPAN_ZERO,
    FEATHER_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 翼纹合规；Degraded 羽密待减；Empty 翼展或羽数为零；Failed 入参非法。 */
sealed interface CraneWingStage {

    data object Ready : CraneWingStage

    data object Degraded : CraneWingStage

    data object Empty : CraneWingStage

    data object Failed : CraneWingStage
}
