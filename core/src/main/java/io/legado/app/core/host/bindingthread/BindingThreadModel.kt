package io.legado.app.core.host.bindingthread

/**
 * 线装书脊纯数据模型（东方美学·线装；状态收口在不可变快照，不持有 UI / 平台类型）。
 *
 * 为什么这样做：书脊缝线的孔位与张力必须可复现回放——迁移器只接收事件、产出快照，
 * 阅读页侧只读快照贴绘；适用条件：纯 JVM 单测、无墙钟、不引用其他 host 包。
 */

/**
 * 书脊孔位（不可变，外部只读）。
 *
 * @property index 孔位序号（输入顺序号，便于追溯来源）。
 * @property y 孔位纵向位置，归一到 [0,1]；越界孔在迁入时丢弃（判据①）。
 */
data class Hole(
    val index: Int,
    val y: Float,
)

/**
 * 缝线状态快照（不可变，外部只读）。
 *
 * @property holes 归一化并按 y 升序稳定排序后的孔位（判据①）。
 * @property tension 缝线张力，钳到 [0,1]（判据③）。
 * @property stitched 已缝孔数，不超过 holes.size（判据⑤）。
 */
data class ThreadState(
    val holes: List<Hole>,
    val tension: Float,
    val stitched: Int,
)

/** 事件封闭集合：书脊侧发动作，归一与缝制规则收口在 [BindingThreadHost]。 */
sealed interface BindingThreadEvent {
    /** 上孔位图；越界孔丢弃、不足三孔标记无法缝制（判据①②）。 */
    data class DataReady(val holes: List<Hole>) : BindingThreadEvent

    /** 拉线增张力；无孔或不足三孔时被拒（判据③④）。 */
    data class Pull(val delta: Float) : BindingThreadEvent

    /** 缝一针；已缝孔数封顶，超出计 noop（判据⑤）。 */
    data object Stitch : BindingThreadEvent

    /** 复位到无孔态。 */
    data object Reset : BindingThreadEvent
}

/** 本包内收口标记：常规接受 / 越界孔丢弃 / 张力钳制 / 不足三孔 / 空态拒入 / 封顶空转。 */
enum class BindingThreadMark {
    PLAIN,
    DROPPED,
    CLAMPED,
    TOO_FEW,
    REJECTED,
    NOOP,
}

/** 宿主四态：Ready / Degraded（有 dropped / clamped / tooFew）/ Empty（无孔）/ Failed。 */
enum class BindingThreadStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
