package io.legado.app.audio

/**
 * 朗读停顿类别（规格 docs/落文-规格切片/落文-原文-03-阅读进度云同步.md:119-123）。
 */
enum class PauseKind {

    /** 典故词：词前后各 200ms，第一优先级。 */
    ALLUSION,

    /** 人名：人名后加 200ms。 */
    NAME,

    /** 地名：地名前后各加 150ms。 */
    PLACE,

    /** 虚词：虚词前加 100ms。 */
    FUNCTION_WORD,

    /** 标点：句末 400ms / 逗号 200ms。 */
    PUNCTUATION,
}

/**
 * 朗读停顿时长策略单源（规格切片-03:119-123）。
 *
 * 〔时长口径〕全部为毫秒；常量在此单处定义，断句器 / 控制器 / 桥接一律引用本对象，
 * 不在各文件内散落字面时长。
 *
 * 〔优先级〕同一字面位置同时命中多类时，按 典故 > 人名 > 地名 > 虚词 > 标点 取一，
 * 时长不叠加；规格示例：典故第一优先级，不能把「四面楚歌」读成「四面/楚歌」。
 */
object TtsPausePolicy {

    /** 典故词前后停顿（ms）。 */
    const val ALLUSION_PAUSE_MS: Int = 200

    /** 人名后停顿（ms）。 */
    const val NAME_PAUSE_MS: Int = 200

    /** 地名前后停顿（ms）。 */
    const val PLACE_PAUSE_MS: Int = 150

    /** 虚词前停顿（ms）。 */
    const val FUNCTION_WORD_PAUSE_MS: Int = 100

    /** 句号 / 问号 / 感叹号后停顿（ms）。 */
    const val SENTENCE_END_PAUSE_MS: Int = 400

    /** 逗号后停顿（ms）。 */
    const val COMMA_PAUSE_MS: Int = 200

    /** 规格枚举虚词：于 / 之 / 而 / 以 / 则 / 者 / 也 / 乎 / 哉 / 焉 / 矣。 */
    val FUNCTION_WORDS: Set<Char> = setOf(
        '于', '之', '而', '以', '则', '者', '也', '乎', '哉', '焉', '矣',
    )

    /** 优先级位次表：下标越小优先级越高，枚举顺序即规格优先级顺序。 */
    private val priorityRank: Map<PauseKind, Int> =
        PauseKind.entries.withIndex().associate { (index, kind) -> kind to index }

    /** 词前停顿（ms）：典故 / 地名 / 虚词有前停顿，人名无前停顿。 */
    fun beforeMs(kind: PauseKind): Int = when (kind) {
        PauseKind.ALLUSION -> ALLUSION_PAUSE_MS
        PauseKind.NAME -> 0
        PauseKind.PLACE -> PLACE_PAUSE_MS
        PauseKind.FUNCTION_WORD -> FUNCTION_WORD_PAUSE_MS
        PauseKind.PUNCTUATION -> 0
    }

    /** 词后停顿（ms）：典故 / 人名 / 地名有后停顿；虚词后停顿为 0。 */
    fun afterMs(kind: PauseKind): Int = when (kind) {
        PauseKind.ALLUSION -> ALLUSION_PAUSE_MS
        PauseKind.NAME -> NAME_PAUSE_MS
        PauseKind.PLACE -> PLACE_PAUSE_MS
        PauseKind.FUNCTION_WORD -> 0
        PauseKind.PUNCTUATION -> 0
    }

    /** 标点后停顿：句号 / 问号 / 感叹号 400ms，逗号 200ms；其余标点返回 0。 */
    fun punctuationAfterMs(ch: Char): Int = when (ch) {
        '。', '！', '？', '!', '?' -> SENTENCE_END_PAUSE_MS
        '，', ',' -> COMMA_PAUSE_MS
        else -> 0
    }

    /**
     * 同位置多类命中时裁决：[a] 是否胜出 [b]。优先级高者胜出；同级取较长时长由
     * 断句器在候选合并时处理，本判定只比位次。
     */
    fun stronger(a: PauseKind, b: PauseKind): Boolean {
        val rankA = priorityRank.getValue(a)
        val rankB = priorityRank.getValue(b)
        return rankA <= rankB
    }
}

/**
 * 数据词典命中查询（典故 / 人名 / 地名）。断句器保持纯 JVM、不持 Context；真实词典由
 * 宿主侧 Provider 适配后注入，未接词典时回落 [NoOpTtsPauseDictionary]，纯标点分段不崩。
 *
 * 〔下标〕返回区间为查询文本的 UTF-16 半开下标；命中不得切断代理对。
 * 〔归一化〕查询文本由断句器完成 `\r\n` / `\r` → `\n` 归一化，适配侧按同一文本取词。
 */
interface TtsPauseDictionary {

    /**
     * 在 [text] 的 [start, end) 区间内查询词典命中；查无命中返回空列表，
     * 不塞假词表、不凭字面猜典故。
     */
    fun lookup(text: String, start: Int, end: Int): List<TtsPauseHit>
}

/** 一条词典命中：[charStart, charEnd) 为 UTF-16 半开命中区间，[kind] 为停顿类别。 */
data class TtsPauseHit(
    val charStart: Int,
    val charEnd: Int,
    val kind: PauseKind,
)

/** 空词典实现：未接 Provider 时回落纯标点分段，命中恒为空列表。 */
object NoOpTtsPauseDictionary : TtsPauseDictionary {
    override fun lookup(text: String, start: Int, end: Int): List<TtsPauseHit> = emptyList()
}
