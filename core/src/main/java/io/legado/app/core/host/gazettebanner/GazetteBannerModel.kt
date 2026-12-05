package io.legado.app.core.host.gazettebanner

/**
 * 邸报横标纯数据模型（东方美学·邸报；状态收口在不可变快照，不持有 UI / 平台类型）。
 *
 * 为什么这样做：卷首横幅的期号 / 标题 / 印鉴必须可按载入事件回放——迁移器只接收事件、
 * 产出快照；适用条件：纯 JVM 单测、无墙钟、不引用其他 host 包。
 */

/**
 * 一期邸报（不可变，外部只读）。
 *
 * @property number 期号；<1 回落 1（判据①）。
 * @property seal 印鉴落款；空白兜底「未钤」（判据③）。
 * @property headline 标题；超 28 字截断补「…」（判据②）。
 */
data class GazetteIssue(
    val number: Int,
    val seal: String,
    val headline: String,
)

/**
 * 横标状态快照（不可变，外部只读）。
 *
 * @property issue 当前期号；未载入为 null（判据⑤）。
 * @property marqueeOffset 横幅跑马灯偏移，回绕在 [0,1)（判据④）。
 */
data class GazetteState(
    val issue: GazetteIssue?,
    val marqueeOffset: Float,
)

/** 事件封闭集合：横幅侧发动作，归一与回绕规则收口在 [GazetteBannerHost]。 */
sealed interface GazetteBannerEvent {
    /** 载入一期邸报；期号 / 标题 / 印鉴各自归一（判据①②③）。 */
    data class Load(val issue: GazetteIssue) : GazetteBannerEvent

    /** 推进跑马灯偏移；无期号时 noop，非有限 delta 被拒（判据④⑤）。 */
    data class AdvanceMarquee(val delta: Float) : GazetteBannerEvent

    /** 复位到无期号态。 */
    data object Reset : GazetteBannerEvent
}

/** 本包内收口标记：常规接受 / 期号非法 / 标题截断 / 印鉴兜底 / 非有限拒入 / 无期号空转。 */
enum class GazetteBannerMark {
    PLAIN,
    INVALID,
    TRUNCATED,
    FILLED,
    REJECTED,
    NOOP,
}

/** 宿主四态：Ready / Degraded（有 invalid / truncated / filled）/ Empty（无期号）/ Failed。 */
enum class GazetteBannerStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
