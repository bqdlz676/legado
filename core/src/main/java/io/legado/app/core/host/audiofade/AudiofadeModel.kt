package io.legado.app.core.host.audiofade

/** 淡入淡出包络模型：纯 JVM 纯数据，本包独立声明记录、快照、事件与四态，不引用其他 host 包。 */

/**
 * 包络四段时间点（毫秒入参）。
 *
 * @property fadeInStartMs 淡入起点；增益 0。
 * @property fadeInEndMs 淡入止点；增益 1000。
 * @property fadeOutStartMs 淡出起点；增益 1000。
 * @property fadeOutEndMs 淡出止点；增益 0。
 */
data class FadeEnvelope(
    val fadeInStartMs: Long,
    val fadeInEndMs: Long,
    val fadeOutStartMs: Long,
    val fadeOutEndMs: Long,
)

/** 包络快照：当前增益恒落在 [0, 1000]；configured 表示包络已定义。 */
data class FadeState(
    val gain: Int,
    val configured: Boolean,
)

/** 事件封闭集合：壳层发动作，迁移规则收口在 [AudiofadeHost]。 */
sealed interface FadeEvent {
    /** 定义包络四段时间点；非法顺序落 Failed。 */
    data class Define(
        val fadeInStartMs: Long,
        val fadeInEndMs: Long,
        val fadeOutStartMs: Long,
        val fadeOutEndMs: Long,
    ) : FadeEvent

    /** 按当前时刻取样增益；越界夹紧到 0。 */
    data class Probe(val nowMs: Long) : FadeEvent

    /** 复位：清空包络（累计统计不清零）。 */
    data object Reset : FadeEvent
}

/** 本包内收口标记：RAMP 渐变段；HOLD 保持满增益；OFF 包络内静音；CLAMPED 越界夹紧；INVALID 参数非法。 */
enum class FadeMark {
    PLAIN,
    RAMP,
    HOLD,
    CLAMPED,
    INVALID,
    OFF,
}

/**
 * 宿主显式四态：[Ready] 常规；[Degraded] 发生过越界夹紧；[Empty] 包络未定义；[Failed] 参数非法。
 */
sealed interface FadeStage {

    data object Ready : FadeStage

    data object Degraded : FadeStage

    data object Empty : FadeStage

    data object Failed : FadeStage
}
