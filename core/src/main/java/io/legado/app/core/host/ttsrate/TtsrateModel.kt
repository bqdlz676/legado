package io.legado.app.core.host.ttsrate

/**
 * 语速换算模型：纯 JVM 纯数据，不持有 UI / 平台类型；
 * 本包独立声明记录、快照、事件与四态，不引用其他 host 包。
 *
 * 裁决口径：App 档位线性映射到引擎倍率；档位越界夹紧到上下界；
 * 倍率结果保留一位小数。默认口径档位 0–100，倍率 0.5–3.0。
 */

/** 换算上下文：档位区间与倍率区间。 */
data class RateContext(
    val minDial: Int,
    val maxDial: Int,
    val minRate: Double,
    val maxRate: Double,
)

/** 宿主快照（不可变，外部只读）；未载上下文时倍率为 0。 */
data class RateState(
    val rate: Double,
    val dial: Int,
    val clamped: Boolean,
    val loaded: Boolean,
    val lastEventMs: Long,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [TtsrateHost]。 */
sealed interface RateEvent {
    /** 载入换算上下文；上下界相等或倒置落 Failed。 */
    data class LoadContext(
        val minDial: Int,
        val maxDial: Int,
        val minRate: Double,
        val maxRate: Double,
    ) : RateEvent

    /** 换算一次档位；nowMs 由壳层传入，本包不读系统钟。 */
    data class Convert(
        val dial: Int,
        val nowMs: Long,
    ) : RateEvent

    /** 复位到初始快照（累计统计不清零）。 */
    data object Reset : RateEvent
}

/** 换算标记：PLAIN 常规；CLAMPED_LOW 低于下界夹紧；CLAMPED_HIGH 高于上界夹紧；EMPTY 未载上下文；INVALID 非法。 */
enum class RateMark {
    PLAIN,
    CLAMPED_LOW,
    CLAMPED_HIGH,
    EMPTY,
    INVALID,
}

/**
 * 宿主显式四态：[Ready] 常规；[Degraded] 发生过夹紧；[Empty] 未载上下文；[Failed] 参数非法。
 */
sealed interface RateStage {

    data object Ready : RateStage

    data object Degraded : RateStage

    data object Empty : RateStage

    data object Failed : RateStage
}
