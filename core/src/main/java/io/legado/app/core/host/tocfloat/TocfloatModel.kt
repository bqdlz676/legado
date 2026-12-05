package io.legado.app.core.host.tocfloat

/**
 * 目录浮层纯数据模型（为什么这样做：把浮层条目序列、当前章与居中章收口成不可变快照；
 * 适用条件：纯 JVM 调度层，供长按呼出的浮动目录复用，三包互不 import）。
 */

/**
 * 单条目录条目（不可变，外部只读）。
 *
 * @property index 条目序号，排序与去重的依据（判据①）。
 * @property title 章节标题；空白时由 Host 兜底为「第 N 章」（判据④）。
 * @property anchored 是否已锚定到正文位置；原样保留。
 */
data class FloatEntry(
    val index: Int,
    val title: String,
    val anchored: Boolean,
)

/**
 * 目录浮层状态快照（不可变，外部只读）。
 *
 * @property entries 去重、兜底、排序与限额之后的条目序列。
 * @property currentIndex 当前章节序号；无条目时为 -1。
 * @property centeredIndex 居中章节序号；恒跟随 currentIndex（判据③）。
 */
data class FloatState(
    val entries: List<FloatEntry>,
    val currentIndex: Int,
    val centeredIndex: Int,
)

/** 事件封闭集合：阅读页侧发动作，去重 / 兜底 / 限额规则收口在 [TocfloatHost]。 */
sealed interface TocfloatEvent {

    /** 载入目录条目；去重保先、空白标题兜底、排序，超 200 条只留当前章前后各 100 条（判据①④⑤）。 */
    data class DataReady(val list: List<FloatEntry>) : TocfloatEvent

    /** 跳到指定章节；越界或不存在被拒（判据②）。 */
    data class Jump(val index: Int) : TocfloatEvent

    /** 复位到无条目态；累计统计不清零。 */
    data object Reset : TocfloatEvent
}

/** 本包内收口标记：常规接受 / 重复去重 / 空白兜底 / 超量裁剪 / 越界拒入。 */
enum class FloatMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 重复 index 保留先到者。 */
    DEDUPED,

    /** 空白标题兜底为「第 N 章」。 */
    FILLED,

    /** 超 200 条只保留当前章前后各 100 条。 */
    TRIMMED,

    /** Jump 越界或条目为空被拒。 */
    REJECTED,
}

/** 宿主四态：Ready / Degraded（有 deduped / filled / trimmed）/ Empty（无条目）/ Failed。 */
enum class FloatStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
