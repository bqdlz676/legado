package io.legado.app.core.host.inkleaf

/**
 * 墨叶纯数据模型（为什么这样做：把页边插图里墨叶的段落归属、字数与叶脉密度收口成不可变快照；
 * 适用条件：纯 JVM 调度层，不持有画布 / 平台类型，三包互不 import，也不引用 core/host 其他子包）。
 */

/**
 * 一片墨叶（不可变，外部只读）。
 *
 * @property paraIndex 归属段落序号，用于同段去重与按序稳定排序（判据③⑤）。
 * @property length 段落字数；< 40 字不配墨叶（判据①），越长叶脉越密（判据②）。
 */
data class Leaf(
    val paraIndex: Int,
    val length: Int,
)

/**
 * 墨叶状态快照（不可变，外部只读）。
 *
 * @property leaves 当前墨叶序列；按 paraIndex 稳定排序（判据⑤）。
 * @property veinDensity 叶脉密度：逐叶取 min(1, 长度/200) 后取均值，整体钳到 [0, 1]（判据②）；无墨叶时为 0。
 */
data class InkleafState(
    val leaves: List<Leaf>,
    val veinDensity: Float,
)

/** 事件封闭集合：墨叶侧发动作，跳过 / 去重 / 截断 / 排序规则收口在 [InkleafHost]。 */
sealed interface InkleafEvent {

    /** 载入段落批次；短段跳过、同段去重、超 12 叶只留最长者、按序重排（判据①③④⑤）。 */
    data class DataReady(val paras: List<Leaf>) : InkleafEvent

    /** 复位到无墨叶态；累计统计不清零。 */
    data object Reset : InkleafEvent
}

/** 本包内收口标记：常规接受 / 短段跳过 / 同段去重 / 超长截断 / 空态或 Failed 拒入。 */
enum class InkleafMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 段落长度 < 40，不配墨叶。 */
    SKIPPED,

    /** 同 paraIndex 重复出现，保留先到者。 */
    DEDUPED,

    /** 墨叶总数超 12，只保留最长的 12 个。 */
    TRIMMED,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,
}

/** 宿主四态：Ready / Degraded（有 skipped / deduped / trimmed）/ Empty（无段落）/ Failed。 */
enum class InkleafStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
