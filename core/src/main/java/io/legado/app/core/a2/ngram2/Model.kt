package io.legado.app.core.a2.ngram2

/**
 * n-gram 统计内核（ngram2）辅助件：三态标记、元组计数回执与裁剪回执。
 *
 * 为什么三态用枚举不散字符串：统计画像要按 PLAIN / ASSUMED / CLAMPED / INVALID 分流
 * 计数，字符串散点会让拼写漂移直接吃掉一整路计数；枚举在编译期兜底检查。
 */

/**
 * n-gram 计数结果标记。
 *
 * - PLAIN：token 充足、阶数合法，元组计数与词表均可直接使用。
 * - ASSUMED：输入非空但 token 数少于阶数，凑不出完整元组，词表只是兜底推定。
 * - CLAMPED：请求阶数超出内核上限，已钳到 [NgramModel2.MAX_ORDER]。
 * - INVALID：token 流为空，或阶数小于 1，本轮不产出可用计数。
 */
enum class NgramMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 一个元组及其出现次数（不可变）。
 *
 * @param gram 有序 token 序列；unigram 时长度为 1
 * @param count 出现次数，恒非负
 */
data class NgramCount(val gram: List<String>, val count: Int)

/**
 * 一趟元组计数回执（不可变）。
 *
 * @param tokens 归一后的 token 序列（保序）
 * @param order 实际使用的阶数；被钳制时见 [mark]
 * @param mark 三态标记，见 [NgramMark2]
 * @param grams 去重后的元组计数，按次数降序、元组拼接词升序排列
 * @param vocabulary 去重词表（token 集合）
 */
data class NgramOutcome(
    val tokens: List<String>,
    val order: Int,
    val mark: NgramMark2,
    val grams: List<NgramCount>,
    val vocabulary: Set<String>,
)

/**
 * 词表裁剪回执（不可变）。
 *
 * @param kept 裁剪后保留的词，按保留序（次数降序、词升序）排列
 * @param dropped 被裁掉的词数（低于门槛或超出容量）
 * @param mark 三态标记；空输入 INVALID，负门槛 / 负容量 CLAMPED，其余 PLAIN
 */
data class PruneResult(val kept: List<String>, val dropped: Int, val mark: NgramMark2)
