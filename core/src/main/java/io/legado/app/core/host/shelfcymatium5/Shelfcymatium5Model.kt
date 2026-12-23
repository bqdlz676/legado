package io.legado.app.core.host.shelfcymatium5

/**
 * 波状檐口（cymatium）纯数据模型（为什么这样做：把波幅、波长与折算出的韵律感 / 是否过噪收口成
 * 不可变快照；适用条件：纯 JVM 内核，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 檐口规格（不可变，外部只读）。
 *
 * @property waveMm 波幅（mm），钳到 [2, 30]，越界计 clamped（判据①）。
 * @property pitchMm 波长（mm），钳到 [10, 120]，越界计 clamped（判据②）。
 */
data class Cymatium5Spec(
    val waveMm: Int,
    val pitchMm: Int,
)

/**
 * 檐口状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格。
 * @property rhythm 韵律感 = 波幅/30×0.5 + (120−波长)/110×0.5，取 min(1) 后钳到 [0,1]（判据③）。
 * @property noisy 是否过噪；波幅 > 24 时 noisy=true，计 noisy（判据④）。
 */
data class Cymatium5State(
    val spec: Cymatium5Spec,
    val rhythm: Float,
    val noisy: Boolean,
)

/** 事件封闭集合：檐口侧发动作，钳制、过噪与幂等校验规则收口在 [Shelfcymatium5Host]。 */
sealed interface Shelfcymatium5Event {

    /** 设波幅（mm）；钳到 [2, 30]，越界计 clamped（判据①）。 */
    data class SetWave(val mm: Int) : Shelfcymatium5Event

    /** 设波长（mm）；钳到 [10, 120]，越界计 clamped（判据②）。 */
    data class SetPitch(val mm: Int) : Shelfcymatium5Event

    /** 复位到未设波幅态；累计统计不清零。 */
    data object Reset : Shelfcymatium5Event
}

/** 本包内收口标记：常规接受 / 双向钳制 / 过噪 / 同值幂等 / 被拒 / 非法输入。 */
enum class Shelfcymatium5Mark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 波幅或波长越界被钳回区间。 */
    CLAMPED,

    /** 波幅 > 24，起伏过噪。 */
    NOISY,

    /** 与当前已存值完全相同，未改状态。 */
    IDEMPOTENT,

    /** 未设波幅 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入落 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / noisy）/ Empty（未设波幅）/ Failed。 */
enum class Shelfcymatium5Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
