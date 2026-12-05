package io.legado.app.core.a2.topicseg2

/**
 * 主题分段内核（topicseg2）辅助件：三态标记、段界打分、分段回执。
 *
 * 本包自声明，不跨包引用，不 import 既有 a2 任何包；相似度在包内自算，不依赖 sim2 / ngram2。
 */
enum class TopicMark2 {

    /** 分段合法，段界打分与最短段长约束均按默认口径算出，无推定、钳制、非法情形。 */
    PLAIN,

    /** 兜底推定态：无显著段界，整段作为一个主题段返回；或短段归并走启发式兜底。 */
    ASSUMED,

    /** 越界钳制态：分段数超出安全上限，尾部段被钳制丢弃。 */
    CLAMPED,

    /** 非法输入态：段落表为空，本轮不产出可用分段。 */
    INVALID,
}

/**
 * 候选段界打分（不可变）。
 *
 * @param afterPara 段界位于该段之后（段下标 0 起）；段界两侧为 [.., afterPara] 与 [afterPara+1, ..]
 * @param score 段界显著度：1 - 滑窗相似度，0.0（两侧同质）..1.0（两侧无重合）
 * @param accepted 是否被接受为正式段界（过阈值且满足最短段长约束）
 */
data class TopicBound2(
    val afterPara: Int,
    val score: Double,
    val accepted: Boolean,
)

/**
 * 一个主题段（不可变）。
 *
 * @param ordinal 段序（0 起）
 * @param startPara 段起始段下标（含）
 * @param endPara 段结束段下标（含）
 * @param score 段内正式段界打分均值；整段返回或单段时为 0.0
 * @param text 段内段落以 \n 连接的归一文本
 */
data class TopicSegment2(
    val ordinal: Int,
    val startPara: Int,
    val endPara: Int,
    val score: Double,
    val text: String,
)

/**
 * 一趟主题分段回执（不可变）。
 *
 * @param segments 主题段序列；非法回执为空表
 * @param bounds 全部候选段界打分（含未接受者），按下标升序
 * @param wholeReturned 是否无显著段界、整段返回为单段
 * @param mark 回执总态：INVALID > CLAMPED > ASSUMED > PLAIN
 */
data class TopicReport2(
    val segments: List<TopicSegment2>,
    val bounds: List<TopicBound2>,
    val wholeReturned: Boolean,
    val mark: TopicMark2,
)
