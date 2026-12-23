package io.legado.app.core.host.dictstack

/**
 * 多源释义栈层模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 自己的条目、栈项与合并序列，不引用其他 host 包）。
 */

/**
 * 一条来自某词典的待合并释义。
 *
 * @property sourceId 来源词典标识；空白视为脏条目，合并时剔除。
 * @property priority 来源优先级；数值越小越靠前。
 * @property definition 释义正文；空白视为脏条目，合并时剔除。
 */
data class DictStackEntry(
    val sourceId: String,
    val priority: Int,
    val definition: String,
)

/**
 * 合并后的一条栈项：释义、来源标记与在序列中的名次（0 起始）。
 *
 * @property definition 释义正文。
 * @property sourceId 命中该释义的来源词典标识。
 * @property rank 序列名次，0 起始。
 */
data class DictStackItem(
    val definition: String,
    val sourceId: String,
    val rank: Int,
)

/**
 * 一次合并的只读序列：栈项列表 + 去重后的来源标记列表（按首现顺序）。
 *
 * @property items 排序去重后的释义栈项。
 * @property sources 出现过的来源标识，按首现顺序去重。
 */
data class DictStackSequence(
    val items: List<DictStackItem>,
    val sources: List<String>,
)

/** 合并判定标记：OK 原样合并；DEDUPED 释义去重；MERGED 多源并入同序；EMPTY 无输入；INVALID 条目全脏。 */
enum class StackMark {

    OK,
    DEDUPED,
    MERGED,
    EMPTY,
    INVALID,
}

/**
 * 释义栈状态机输入事件封闭集合。
 *
 * 视觉层只把多源释义翻译成这些事件；排序、去重与来源标记规则全部收口在
 * [DictstackHost]，外部不得就地改栈项。
 */
sealed interface StackEvent {

    /** 批量压入一组待合并释义，重算整栈。 */
    data class Push(
        val entries: List<DictStackEntry>,
    ) : StackEvent

    /** 追加单条释义到当前栈，重算整栈。 */
    data class Append(
        val entry: DictStackEntry,
    ) : StackEvent

    /** 复位：回到空栈初始态；累计统计不清零。 */
    data object Reset : StackEvent
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class StackStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
