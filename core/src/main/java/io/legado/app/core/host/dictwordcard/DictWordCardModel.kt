package io.legado.app.core.host.dictwordcard

/**
 * 词典词条卡片状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明自己的
 * 数据、事件、标记与四态枚举，不引用同批另外两包（pageslider / readingfontwizard）。
 */

/**
 * 单个义项。
 *
 * @property pos 词性标签（如 n. / v. / adj.）。
 * @property meaning 释义文本；空白释义在入表时被过滤。
 */
data class WordSense(
    val pos: String,
    val meaning: String,
)

/**
 * 词条卡片。
 *
 * @property word 词条头。
 * @property phonetic 音标；null 表示缺音标，展示侧回落空串、不占位斜杠。
 * @property senses 义项清单；入表时已过滤空白释义并按词性稳定排序。
 * @property source 词条来源标识。
 */
data class WordCard(
    val word: String,
    val phonetic: String?,
    val senses: List<WordSense>,
    val source: String,
)

/**
 * 卡片快照（不可变，外部只读）。
 *
 * @property card 当前卡片；null 表示无卡片。
 * @property expanded 义项区是否展开。
 * @property star 是否收藏。
 */
data class WordCardState(
    val card: WordCard?,
    val expanded: Boolean,
    val star: Boolean,
)

/** 事件封闭集合：视觉侧发动作，迁移规则收口在 [DictWordCardHost]。 */
sealed interface DictWordCardEvent {

    /** 载入一张卡片；宿主负责过滤空白释义、稳定排序、音标缺省计数。 */
    data class Load(val card: WordCard) : DictWordCardEvent

    /** 展开 / 收起义项区；义项 ≤2 时本就全显示，记 noop。 */
    data object ToggleExpand : DictWordCardEvent

    /** 切换收藏；无卡片时被拒。 */
    data object ToggleStar : DictWordCardEvent

    /** 清空当前卡片，保留累计统计。 */
    data object Clear : DictWordCardEvent

    /** 回到初始无卡片快照，保留累计统计。 */
    data object Reset : DictWordCardEvent
}

/**
 * 本包内收口标记。[PLAIN] 常规；[REJECTED] 无卡片触发收藏 / 展开；[NOOP] 义项过少展开无效；
 * [DROPPED] 空白释义被过滤；[NULL_PHONETIC] 音标缺省；[ORDERED] 义项按词性重排。
 */
enum class DictWordCardMark {
    PLAIN,
    REJECTED,
    NOOP,
    DROPPED,
    NULL_PHONETIC,
    ORDERED,
}

/** 宿主四态：Ready / Degraded（有 dropped / nullPhonetic）/ Empty（无卡片）/ Failed（预留）。 */
enum class DictWordCardStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
