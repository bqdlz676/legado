package io.legado.app.core.host.sealribbon

/**
 * 印绶状态契约（东方美学；印章系挂绶带，按印重与悬挂时长算绶带垂坠角度，
 * 纯 JVM 内核，不持有 UI / 平台类型）。
 *
 * 为什么这样做：垂坠是「重量拉偏 + 时长拉长」的合成量，故把钳制、累加与封顶
 * 收口在不可变快照里；本包与其他 host 子目录互不 import，时长由事件携带，
 * Host 不取系统时钟。
 */

/**
 * 绶带垂坠快照（不可变，外部只读）。
 *
 * @property weightG 印章重量（g），钳到 [5, 120]（判据①）。
 * @property hangMs 累计悬挂时长（ms），仅在悬挂中累加（判据②）。
 * @property angleDeg 当前垂坠角度（度），钳到 [0, 18]（判据③）。
 */
data class RibbonDrop(
    val weightG: Float,
    val hangMs: Long,
    val angleDeg: Float,
)

/**
 * 印绶状态快照（不可变，外部只读）。
 *
 * @property drop 归一化之后的垂坠数据。
 * @property anchored 当前是否悬挂中；未悬挂时 [RibbonDrop.hangMs] 为 0（判据④⑤）。
 */
data class SealribbonState(
    val drop: RibbonDrop,
    val anchored: Boolean,
)

/** 事件封闭集合：挂印 / 计时长 / 解绶 / 复位；迁移规则收口在 [SealribbonHost]。 */
sealed interface SealribbonEvent {
    /** 挂印；重量越界钳到 [5,120] 计 clamped（判据①）。 */
    data class Hang(val weightG: Float) : SealribbonEvent

    /** 计一段悬挂时长；仅悬挂中累加，deltaMs ≤0 被拒（判据②）。 */
    data class Tick(val deltaMs: Long) : SealribbonEvent

    /** 解绶；hangMs 归零但重量保留（判据④）。 */
    data object Unhang : SealribbonEvent

    /** 复位到未悬挂态。 */
    data object Reset : SealribbonEvent
}

/** 处置标记：常规接受 / 重量钳制 / 拒入 / 未悬挂空转 / 已解绶。 */
enum class SealribbonMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 重量越界被钳回 [5, 120] g。 */
    CLAMPED,

    /** 未悬挂计数 / 非悬挂态解绶 / Failed 挡回。 */
    REJECTED,

    /** 未悬挂时收到 Tick，不改变状态。 */
    NOOP,

    /** 已解绶：时长归零、重量保留。 */
    UNHUNG,
}

/** 宿主四态：Ready / Degraded(有 clamped) / Empty(未悬挂) / Failed(携带 reason)。 */
enum class SealribbonStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
