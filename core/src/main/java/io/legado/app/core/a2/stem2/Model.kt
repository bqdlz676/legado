package io.legado.app.core.a2.stem2

/**
 * 词缀切分内核（stem2）辅助件：三态标记、剥离结果与候选回执。
 *
 * 为什么三态用枚举不散字符串：统计画像要按 PLAIN / ASSUMED / CLAMPED / INVALID
 * 分流计数，字符串散点会让拼写漂移直接吃掉一整路计数；枚举在编译期兜底检查。
 */

/**
 * 词形剥离结果标记。
 *
 * - PLAIN：词形合法，有或无命中词缀，回执均可直接使用。
 * - ASSUMED：命中词缀但剩余词干过短（<2 字符），剥离结果只是兜底推定。
 * - CLAMPED：词长超上限，已截断到合法长度后再剥离，词干不是原词完整形态。
 * - INVALID：空白输入或含非字母字符，本轮不产出可用词干。
 */
enum class StemMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 单侧剥离结果（不可变）。
 *
 * @param stem 剥离后的剩余串
 * @param affix 命中的词缀；未命中为空串
 * @param hit 是否命中词缀表
 */
data class StripResult(val stem: String, val affix: String, val hit: Boolean)

/**
 * 一个还原候选（不可变）。
 *
 * @param stem 候选词干
 * @param prefix 剥掉的前缀；无前缀为空串
 * @param suffix 剥掉的后缀；无后缀为空串
 * @param score 排序分：双侧剥离加分高于单侧，词缀越长加分越多
 */
data class AffixCandidate(
    val stem: String,
    val prefix: String,
    val suffix: String,
    val score: Int,
)

/**
 * 一趟词缀切分回执（不可变）。
 *
 * @param original 原词
 * @param chosen 排序后的首选候选；无合法候选为 null
 * @param candidates 全部合法候选（已排序）
 * @param mark 三态标记，见 [StemMark2]
 * @param strippedPrefix 首选剥掉的前缀；未命中为空串
 * @param strippedSuffix 首选剥掉的后缀；未命中为空串
 */
data class StemOutcome(
    val original: String,
    val chosen: AffixCandidate?,
    val candidates: List<AffixCandidate>,
    val mark: StemMark2,
    val strippedPrefix: String,
    val strippedSuffix: String,
)
