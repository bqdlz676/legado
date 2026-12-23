package io.legado.app.core.host.wavemix

/** 两段动效叠加模型：纯 JVM 纯数据，本包独立声明记录、事件与四态，不引用其他 host 包。 */

/** 动效片段的位置与透明度快照（纯 Double，不碰 Canvas）。 */
data class MixSegment(
    val x: Double,
    val y: Double,
    val alpha: Double,
)

/**
 * 叠加快照：[x]/[y]/[alpha] 为混合结果；[usedFallback] 表示权重和为 0、已回退到主段；
 * [configured] 表示已完成至少一次叠加。
 */
data class MixState(
    val x: Double,
    val y: Double,
    val alpha: Double,
    val usedFallback: Boolean,
    val configured: Boolean,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [WavemixHost]。 */
sealed interface MixEvent {
    /** 按两段权重混合位置与透明度；权重和为 0 时回退主段。nowMs 仅作入参，不读系统钟。 */
    data class Blend(
        val mainX: Double,
        val mainY: Double,
        val mainAlpha: Double,
        val altX: Double,
        val altY: Double,
        val altAlpha: Double,
        val mainWeight: Double,
        val altWeight: Double,
        val nowMs: Long,
    ) : MixEvent

    /** 复位：清空上一次叠加结果（累计统计不清零）。 */
    data object Reset : MixEvent
}

/** 本包内收口标记：PLAIN 常规；MIXED 正常加权混合；FALLBACK 权重和为 0 回退主段；INVALID 参数非法；OFF 尚无叠加结果。 */
enum class MixMark {
    PLAIN,
    MIXED,
    FALLBACK,
    INVALID,
    OFF,
}

/** 宿主显式四态：[Ready] 常规；[Degraded] 负权重被夹紧为 0；[Empty] 尚无叠加结果；[Failed] 参数非法。 */
sealed interface MixStage {

    data object Ready : MixStage

    data object Degraded : MixStage

    data object Empty : MixStage

    data object Failed : MixStage
}
