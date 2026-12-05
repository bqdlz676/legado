package io.legado.app.core.a2.sim2

/**
 * 相似度内核（sim2）辅助件：三态标记、分级带与比对回执。
 *
 * 为什么分级用枚举不散字符串：上层画像要按 IDENTICAL / CLOSE / PARTIAL / DISTANT
 * 分流计数，字符串散点会让阈值文案漂移直接吃掉一整路计数；枚举在编译期兜底检查。
 */

/**
 * 比对结果标记。
 *
 * - PLAIN：两串均可解析，各距离与相似度均按默认口径算出。
 * - ASSUMED：某一算法在空串 / 极短串上只能给兜底值（0.0 距离除外），结果仅供参考。
 * - CLAMPED：加权代价或前缀提升系数越界，已钳到合法区间。
 * - INVALID：任一输入为空白，本轮不产出可用比对结果。
 */
enum class SimMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 相似度分级带（按相似度分数由高到低）。
 *
 * - IDENTICAL：分数等于 1.0，两串完全相同。
 * - CLOSE：达到接近阈值 [SimThresholds.close]。
 * - PARTIAL：达到部分相似阈值 [SimThresholds.partial]，未到接近阈值。
 * - DISTANT：低于部分相似阈值。
 * - INVALID：输入非法，不参与分级。
 */
enum class SimBand2 { IDENTICAL, CLOSE, PARTIAL, DISTANT, INVALID }

/**
 * 分级阈值（不可变）。
 *
 * @param close 接近阈值，默认 0.8
 * @param partial 部分相似阈值，默认 0.5；须 <= close
 */
data class SimThresholds(val close: Double = 0.8, val partial: Double = 0.5)

/**
 * 一趟双串比对回执（不可变）。
 *
 * @param a 原串 a
 * @param b 原串 b
 * @param levenshtein 单位代价编辑距离
 * @param weighted 加权编辑距离；权重非法时为 -1
 * @param jaro Jaro 相似度，0.0..1.0
 * @param jaroWinkler Jaro-Winkler 相似度，0.0..1.0
 * @param cosine 字符 n-gram 余弦相似度，0.0..1.0
 * @param band 按余弦落入的分级带
 * @param mark 三态标记，见 [SimMark2]
 */
data class SimOutcome(
    val a: String,
    val b: String,
    val levenshtein: Int,
    val weighted: Int,
    val jaro: Double,
    val jaroWinkler: Double,
    val cosine: Double,
    val band: SimBand2,
    val mark: SimMark2,
)
