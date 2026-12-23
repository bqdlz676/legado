package io.legado.app.core.host.shelfcatena

/**
 * 书链索（catena）纯数据模型（为什么这样做：把链节数、单节长度与折算出的连续度 / 是否脆弱
 * 收口成不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 链索规格（不可变，外部只读）。
 *
 * @property links 链节数，钳到 [2, 20]，越界计 clamped（判据①）。
 * @property linkMm 单节长度（毫米），钳到 [10, 90]，越界计 clamped（判据②）。
 */
data class CatenaSpec(
    val links: Int,
    val linkMm: Int,
)

/**
 * 链索状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property continuity 连续度 = 链节数/20×0.55 + 节长/90×0.45，取 min(1) 后钳到 [0,1]（判据③）。
 * @property brittle 是否脆弱；节长 < 25 时 brittle=true，计 brittle（判据④）。
 */
data class CatenaState(
    val spec: CatenaSpec,
    val continuity: Float,
    val brittle: Boolean,
)

/** 事件封闭集合：链索侧发动作，钳制、脆弱与幂等校验规则收口在 [ShelfcatenaHost]。 */
sealed interface CatenaEvent {

    /** 设链节数；钳到 [2, 20]，越界计 clamped（判据①）。 */
    data class SetLinks(val n: Int) : CatenaEvent

    /** 设单节长度；须先设链节数，否则被拒；钳到 [10, 90]，越界计 clamped（判据②）。 */
    data class SetLink(val mm: Int) : CatenaEvent

    /** 复位到未设链节态；累计统计不清零。 */
    data object Reset : CatenaEvent
}

/** 本包内收口标记：常规接受 / 双向钳制 / 脆弱 / 同值幂等 / 被拒 / 非法输入。 */
enum class CatenaMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 链节数或节长越界被钳回区间。 */
    CLAMPED,

    /** 节长 < 25，链索偏脆弱。 */
    BRITTLE,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设链节 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非法输入落 Failed（本包入参为 Int，此分支不可达，仅契约留口）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / brittle）/ Empty（未设链节）/ Failed。 */
enum class CatenaStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
