package io.legado.app.core.host.bookstrap

/**
 * 精装书脊起脊带纯数据模型（为什么这样做：把带位归一、带宽按书厚缩放与同序去重收口成
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 起脊带（不可变，外部只读）。
 *
 * @property index 带序序号，同序重复保留先到者（判据⑤）。
 * @property position 带位归一化位置，钳到 [0, 1]（判据②）。
 * @property widthMm 带宽毫米值，按书厚缩放后钳到 [2, 12]（判据③④）。
 */
data class BandSpec(
    val index: Int,
    val position: Float,
    val widthMm: Float,
)

/**
 * 书脊带状态快照（不可变，外部只读）。
 *
 * @property bands 归一、去重之后的起脊带序列。
 * @property thicknessMm 书厚毫米，钳到 [8, 80]；未设厚度时为 0（判据①⑥）。
 */
data class StrapState(
    val bands: List<BandSpec>,
    val thicknessMm: Float,
)

/** 事件封闭集合：装订侧发动作，归一与缩放规则收口在 [BookstrapHost]。 */
sealed interface BookstrapEvent {

    /** 设书厚；钳到 [8, 80]，已有带按新厚度重算带宽（判据①④）。 */
    data class SetThickness(val mm: Float) : BookstrapEvent

    /** 载入起脊带；位置钳制、同序去重保留先到者、带宽按当前书厚缩放（判据②③④⑤）。 */
    data class DataReady(val bands: List<BandSpec>) : BookstrapEvent

    /** 复位到未设厚度态；累计统计不清零。 */
    data object Reset : BookstrapEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 同序去重 / 空态拒入 / 非有限输入进 Failed。 */
enum class BookstrapMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 书厚 / 带位 / 带宽越界被钳回。 */
    CLAMPED,

    /** 同序折叠，保留先到者。 */
    DEDUPED,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / deduped）/ Empty（未设厚度）/ Failed。 */
enum class BookstrapStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
