package io.legado.app.core.host.quotecopy

/**
 * 摘录复制文案状态机模型（引文块 · 四要素拼装）。纯 JVM 纯数据，不持有任何 UI /
 * 平台类型；本包独立声明自己的输入、块结果与状态枚举，不引用其他 host 包。
 */

/**
 * 一次引文拼装请求。
 *
 * @property excerpt 摘录正文；空白串视为无摘录，落 Empty。
 * @property bookTitle 书名；null 或空白视为缺项，按序省略。
 * @property chapterTitle 章节名；null 或空白视为缺项。
 * @property pageLabel 页码标签；null 或空白视为缺项。
 * @property nowMs 摘录时间（epoch 毫秒）；负值视为缺项；不读系统钟，一律由入参带入。
 */
data class QuoteInput(
    val excerpt: String,
    val bookTitle: String?,
    val chapterTitle: String?,
    val pageLabel: String?,
    val nowMs: Long,
)

/**
 * 拼装后的引文块（不可变，外部只读）。
 *
 * @property lines 文案行清单；缺项不占行，清单内不含空串。
 * @property text 行清单以换行连成的整块文案。
 */
data class QuoteBlock(
    val lines: List<String>,
    val text: String,
)

/**
 * 引文快照（不可变，外部只读）。
 *
 * @property block 当前引文块；Empty / Failed 态下为空块。
 * @property providedCount 本次提供了的要素数（书名 / 章节 / 页码 / 时间，0–4）。
 */
data class QuoteState(
    val block: QuoteBlock,
    val providedCount: Int,
)

/** 事件封闭集合：视觉侧发动作，拼装规则收口在 [QuotecopyHost]。 */
sealed interface QuoteEvent {
    /** 按四要素拼装引文块；缺项按序省略，不留空行。 */
    data class Compose(val input: QuoteInput) : QuoteEvent

    /** 上下文缺失 / 无法装载，落 Failed。 */
    data class DataMissing(val reason: String) : QuoteEvent

    /** 复位：清空引文块。 */
    data object Reset : QuoteEvent
}

/** 本包内收口标记。[PLAIN] 要素齐全；[PARTIAL] 有缺项省略；[INVALID] 请求非法；[DEGRADED] 数据经降级处置。 */
enum class QuoteVerdict { PLAIN, PARTIAL, INVALID, DEGRADED }

/**
 * 宿主四态：[Ready] 要素齐全；[Degraded] 有要素缺省；[Empty] 无摘录正文；[Failed] 上下文缺失。
 */
enum class QuoteStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
