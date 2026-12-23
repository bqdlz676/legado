package io.legado.app.core.host.shelfantefix2

/**
 * 瓦当（antefix）纯数据模型（为什么这样做：把瓦宽、是否压紧与折算出的密封度 / 是否渗漏收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 瓦当规格（不可变，外部只读）。
 *
 * @property tileMm 瓦宽（毫米），钳到 [60, 320]，越界计 clamped（判据①）。
 * @property fixed 是否已压紧；布尔无前置依赖，未设瓦宽前也可下发（判据②）。
 */
data class Antefix2Spec(
    val tileMm: Int,
    val fixed: Boolean,
)

/**
 * 瓦当状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property seal 密封度：压紧时 = 瓦宽/320，取 min(1) 后钳到 [0,1]；未压紧恒为 0（判据③）。
 * @property leaking 是否渗漏；未压紧或瓦宽 < 100 时 leaking=true，计 leaking（判据④）。
 */
data class Antefix2State(
    val spec: Antefix2Spec,
    val seal: Float,
    val leaking: Boolean,
)

/** 事件封闭集合：瓦当侧发动作，钳制、渗漏与幂等校验规则收口在 [Shelfantefix2Host]。 */
sealed interface Shelfantefix2Event {

    /** 设瓦宽（毫米）；钳到 [60, 320]，越界计 clamped（判据①）。 */
    data class SetTile(val mm: Int) : Shelfantefix2Event

    /** 设是否压紧；布尔无前置依赖（判据②）。 */
    data class SetFixed(val v: Boolean) : Shelfantefix2Event

    /** 复位到未设瓦宽态；累计统计不清零。 */
    data object Reset : Shelfantefix2Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 渗漏 / 同值幂等 / 被拒 / 非法输入。 */
enum class Shelfantefix2Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 瓦宽越界被钳回区间。 */
    CLAMPED,

    /** 未压紧或瓦宽 < 100，接口渗漏。 */
    LEAKING,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed（本包入参全 Int，此枚举仅为收口保留）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / leaking）/ Empty（未设瓦宽）/ Failed。 */
enum class Shelfantefix2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
