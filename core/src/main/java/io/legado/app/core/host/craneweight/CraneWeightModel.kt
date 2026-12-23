package io.legado.app.core.host.craneweight

/**
 * 鹤纹压印包：压深与纸厚推算凸高（剩余承印厚度），判断是否压穿并给建议压深。
 * 纯 JVM 纯整数，本包独立声明，不依赖其他包间符号。
 */

/**
 * 压印测算结果（全部整数，禁 null 兜底）。
 *
 * @property pressDepth 压深（入参原值）。
 * @property paperThickness 纸厚（入参原值）。
 * @property bulgeHeight 凸高余量（纸厚 - 压深；压穿后为负，表示超深）。
 * @property punctured 是否压穿（压深超过纸厚的五分之三）。
 * @property advisedDepth 建议压深。
 */
data class CraneWeightResult(
    val pressDepth: Int,
    val paperThickness: Int,
    val bulgeHeight: Int,
    val punctured: Boolean,
    val advisedDepth: Int,
)

/** 事件封闭集合：壳层发动作，测算规则收口在 [CraneWeightHost]。 */
sealed interface CraneWeightEvent {

    /** 按压深与纸厚测算；负值落 Failed，压深或纸厚为 0 落 Empty。 */
    data class Measure(
        val pressDepth: Int,
        val paperThickness: Int,
        val nowMs: Long,
    ) : CraneWeightEvent

    /** 复位：清空测算结果（累计统计不清零）。 */
    data object Reset : CraneWeightEvent
}

/** 收口标记：READY 压深合规；PUNCTURED 压穿待减；DEPTH_ZERO 压深为零；PAPER_ZERO 纸厚为零；INVALID 入参非法。 */
enum class CraneWeightMark {
    READY,
    PUNCTURED,
    DEPTH_ZERO,
    PAPER_ZERO,
    INVALID,
}

/** 宿主显式四态：Ready 压印合规；Degraded 压穿待减；Empty 压深或纸厚为零；Failed 入参非法。 */
sealed interface CraneWeightStage {

    data object Ready : CraneWeightStage

    data object Degraded : CraneWeightStage

    data object Empty : CraneWeightStage

    data object Failed : CraneWeightStage
}
