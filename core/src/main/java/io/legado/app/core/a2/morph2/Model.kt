package io.legado.app.core.a2.morph2

/**
 * 词形归一内核（morph2）辅助件：三态标记与归一回执。
 *
 * 为什么三态用枚举不散字符串：上层统计画像要按 PLAIN/ASSUMED/CLAMPED/INVALID 分流
 * 计数，字符串散点会让拼写漂移直接吃掉一整路计数；枚举在编译期兜底检查。
 */

/**
 * 归一结果标记。
 *
 * - PLAIN：全流程强归一，无兜底、无钳制、无脏输入。
 * - ASSUMED：结果含本表未覆盖的符号字符，归一只是兜底推定，上层可据此降权展示。
 * - CLAMPED：词形键长度被上限截断，键不是完整词形。
 * - INVALID：输入空白或长度上限非法，本轮未产出可用词形。
 */
enum class MorphMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 一轮词形归一回执。
 *
 * @param lemma 归一后的词形（叠字折叠、语气尾剥离、简繁与异体归一后的整串）
 * @param key 词形键：小写、去空白与标点后的可比对串；被上限截断时见 [mark]
 * @param mark 三态标记，见 [MorphMark2]
 * @param redupCollapsed 是否发生过相邻叠字折叠
 * @param suffixStripped 是否剥离过尾部语气词
 * @param converted 是否命中过简繁 / 异体归一表
 * @param unmapped 本表未覆盖、原样透传的符号字符（按原序）；字母数字与汉字不在此列
 */
data class MorphOutcome(
    val lemma: String,
    val key: String,
    val mark: MorphMark2,
    val redupCollapsed: Boolean,
    val suffixStripped: Boolean,
    val converted: Boolean,
    val unmapped: List<Char>,
)
