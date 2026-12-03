package io.legado.app.ui.speak

/**
 * 朗读队列分句与停顿插入的段模型、sealed 状态、事件与集中阈值（纯 Kotlin，不碰平台、
 * 视图类型与 SharedPreferences）。
 *
 * 为什么存在：阅读页喇叭朗读需要把一章正文排成「一句朗读 → 段间停顿 → 下一句朗读」
 * 的队列序列。若用可空句串加布尔承载，空正文、纯标点、负停顿、非法上限、切后仍超引擎
 * 容量这些边界会藏进默认值兜底；本件把每个出口钉成 sealed 分支，消费方按态穷尽，
 * 不读成 `null` 兜底，也不静默降级。
 *
 * 〔分工划界〕
 * - 本件只定义模型、状态、事件与阈值；分句、二次切分与停顿编排规则见 [SpeakQueueSplitter]。
 * - `core/voice/SpeechChunkPlanner` 出续读切块决策（边界类型、部分块偏移），不定停顿时长；
 *   本件出朗读队列项（句条目 + 段间停顿条目），不接 TTS 引擎、不起线程、不读时钟。
 * - 词表层停顿（人名 / 地名 / 虚词）归词表规则件，本件不做词表扫描。
 */

/**
 * 队列条目类别：朗读句 / 段间停顿。
 */
enum class SpeakEntryKind {

    /** 朗读句条目：text 为原文逐字切片，pauseMillis 恒 0（停顿由相邻 PAUSE 条目承载）。 */
    SENTENCE,

    /** 段间停顿条目：text 恒为空串，pauseMillis 为本次编排的段间停顿时长（毫秒）。 */
    PAUSE,
}

/**
 * 分句排队拒绝原因码：与 [SpeakQueueState.Rejected] 分支一一对应，供上层按码分支提示，
 * 不靠匹配字符串猜原因。
 */
enum class SpeakRejectReason {

    /** 空正文：空串 / 纯空白，连可切字符都没有。 */
    EMPTY_TEXT,

    /** 纯标点：可见字符全是标点 / 空白，没有可朗读的正文。 */
    ONLY_PUNCTUATION,

    /** 停顿毫秒为负：停顿时长不能为负值，须上层回传非负时长。 */
    NEGATIVE_PAUSE,

    /** 单句上限非法：字数上限 ≤ 0，切分容量无意义。 */
    INVALID_LIMIT,

    /** 切后单句仍超引擎上限：二次切分后仍有条目超出引擎硬顶，拒载交上层分段排队。 */
    SENTENCE_OVER_ENGINE_LIMIT,
}

/**
 * 朗读队列集中阈值：字数上限、引擎硬顶、默认停顿只在此处出现一次，改口径只改本对象，
 * 不在切分器与调用方散落魔法数。
 */
object SpeakQueueLimits {

    /**
     * 默认单句字数上限（兜底口径）。规格切片未给单句字数；沿用同域既有切块件
     * `core/src/main/java/io/legado/app/core/voice/SpeechChunkPlanner.kt:24` 的 120 字
     * 经验量级；规格补条目后回填此处并改单测夹具。
     */
    const val DEFAULT_MAX_SENTENCE_CHARS: Int = 120

    /**
     * 引擎单块字数硬顶（兜底口径）。规格切片未给引擎容量上限；取 500——超过 500 字的
     * 朗读块超出常规 TTS 单次合成稳妥区间，二次切分后仍触顶即落
     * [SpeakRejectReason.SENTENCE_OVER_ENGINE_LIMIT]，不在本件内静默硬切。
     */
    const val ENGINE_MAX_CHARS: Int = 500

    /**
     * 默认段间停顿时长（毫秒）。锚点：`docs/落文-规格切片/落文-原文-03-阅读进度云同步.md:123`
     * 原文「句号/问号/感叹号 400ms，逗号 200ms」；本件段间停顿取句末档 400ms。
     */
    const val DEFAULT_PAUSE_MILLIS: Int = 400
}

/**
 * 单个队列条目（不可变；序号在本次返回序列内 0 起递增，不回跳）。
 *
 * @property seq 条目序号：0 起，按朗读顺序单调递增。
 * @property kind 条目类别：朗读句或段间停顿。
 * @property text 条目文本：SENTENCE 为原文逐字切片，未 trim、未补省略号；PAUSE 恒为空串。
 * @property pauseMillis 段间停顿时长（毫秒）：仅 PAUSE 条目携带入参时长；SENTENCE 恒 0。
 */
data class SpeakQueueEntry(
    val seq: Int,
    val kind: SpeakEntryKind,
    val text: String,
    val pauseMillis: Int,
)

/**
 * 朗读分句排队状态机全部出口；消费方按态穷尽分支，禁止把拒绝读成 `null` 或静默兜底。
 */
sealed interface SpeakQueueState {

    /** 待排队：复位后的初始态，不携带任何句串；编排发起前的空出口，不伪装成已排队或拒绝。 */
    object Idle : SpeakQueueState

    /**
     * 已排队：队列条目序列已产出；[entries] 按朗读顺序，序号单调递增，句条目相邻处夹一条停顿。
     *
     * @property entries 队列条目序列（句 / 停顿交替，末尾不留停顿条目）。
     * @property sentenceCount 朗读句条目数。
     * @property pauseCount 段间停顿条目数；恰为 `sentenceCount - 1`（句子数为 0 时为 0）。
     */
    data class Queued(
        val entries: List<SpeakQueueEntry>,
        val sentenceCount: Int,
        val pauseCount: Int,
    ) : SpeakQueueState

    /**
     * 拒绝：输入校验或容量闸门未过，不进入任何排队态；携带原因码与人读说明以便上层修正。
     *
     * @property reason 机器判定的拒绝原因码。
     * @property message 人读说明，写清命中哪一维度与阈值口径。
     */
    data class Rejected(
        val reason: SpeakRejectReason,
        val message: String,
    ) : SpeakQueueState
}

/**
 * 状态机事件：发起一轮分句排队，或复位回待排队态。本件状态迁移无内部可变状态，
 * 复位与持有由上层完成。
 */
sealed interface SpeakQueueEvent {

    /**
     * 用正文与编排参数发起一轮分句排队。
     *
     * @property text 待朗读正文段落。
     * @property maxSentenceChars 单句（单块）字数上限；须 > 0。
     * @property pauseMillis 段间停顿时长（毫秒）；须 ≥ 0。
     */
    data class Enqueue(
        val text: String,
        val maxSentenceChars: Int,
        val pauseMillis: Int,
    ) : SpeakQueueEvent

    /** 复位回待排队态；本件不持有可变状态，复位由上层触发。 */
    object Reset : SpeakQueueEvent
}
