package io.legado.app.core.host.shelfcrepidoma3

/**
 * 台基层（crepidoma3）纯数据模型。
 * 为什么这样做：把层数与基座厚收口成不可变快照，承托感与缺损判定由 Host 归一后回填；
 * 适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与 core/host 其他子包互不 import。
 * （`shelfcrepidoma` / `shelfcrepidoma2` 旧包已占，类型名带 3 后缀避让。）
 */

/**
 * 台基规格（不可变，外部只读）。
 *
 * @property courses 层数，钳到 [1, 8]，越界计 clamped（判据①）。
 * @property plinthMm 基座厚 mm，钳到 [180, 1000]，越界计 clamped（判据②）。
 */
data class Crepidoma3Spec(
    val courses: Int,
    val plinthMm: Int,
)

/**
 * 台基状态快照（不可变，外部只读）。
 *
 * @property spec 当前层数与基座厚；未设层数时为 Empty（判据⑥）。
 * @property footing 承托感 = min(1, 层数/8×0.45 + 基座厚/1000×0.55)，钳到 [0,1]（判据③）。
 * @property chipped 是否缺损；基座厚严格小于 260 时为 true，计 chipped（判据④）。
 */
data class Crepidoma3State(
    val spec: Crepidoma3Spec,
    val footing: Float,
    val chipped: Boolean,
)

/** 事件封闭集合：设层数 / 设基座厚 / 复位；钳制、缺损与幂等规则收口在 [ShelfCrepidoma3Host]。 */
sealed interface Shelfcrepidoma3Event {

    /** 设层数；钳到 [1, 8]，越界计 clamped（判据①）。 */
    data class SetCourses(val n: Int) : Shelfcrepidoma3Event

    /** 设基座厚 mm；钳到 [180, 1000]，越界计 clamped（判据②）。 */
    data class SetPlinth(val mm: Int) : Shelfcrepidoma3Event

    /** 复位到未设层数态；累计统计不清零。 */
    data object Reset : Shelfcrepidoma3Event
}

/** 本包内收口标记：常规接受 / 层数或基座厚钳制 / 缺损触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class ShelfCrepidoma3Mark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 层数或基座厚越界被钳回区间。 */
    CLAMPED,

    /** 基座厚严格小于 260，台基缺损。 */
    CHIPPED,

    /** 连续相同 (courses, plinthMm)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed（本包入参均为 Int，此分支不可达，仅随标记契约保留）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / chipped）/ Empty（未设层数）/ Failed。 */
enum class ShelfCrepidoma3Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
