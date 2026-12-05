package io.legado.app.core.a2.phon2

/**
 * 拼音切分三态标记。
 *
 * 为什么三态收敛成枚举而不是散字符串：切分回执要进统计画像与上层校对链路，
 * 字符串标记容易在链路里被改写或漏判；枚举把「正常 / 推定 / 钳制 / 非法」
 * 钉死成类型约束，编译期即可兜底检查。
 */
enum class PhonMark2 {

    /** 正常：音节边界、声母韵母与元音归一均按表内口径命中。 */
    PLAIN,

    /** 推定：书写体未标 umlaut，按 j/q/x/y 后 u 读 ü 的规则推定归一。 */
    ASSUMED,

    /** 钳制：片段越出可解析长度 / 字符族，收口到边界值后继续。 */
    CLAMPED,

    /** 非法：无法切分为任何合法音节，占位保留原片段，不猜读音。 */
    INVALID,
}

/**
 * 切分出的单个音节回执。
 *
 * @param raw 原始片段（字母与尾调数字，隔音符已剥离）
 * @param normalized ü/v/u 归一后的字母体（不含尾调数字）
 * @param onset 识别出的声母；零声母为空串
 * @param final 识别出的韵母；非法片段为空串
 * @param start 在原串中的起始下标（含）
 * @param end 在原串中的结束下标（不含）
 * @param afterApostrophe 该音节由隔音符 `'` 显式标注前界
 * @param vowelInferred 归一过程中把 u 推定成 ü（j/q/x/y 后）
 * @param mark 三态标记
 * @param note 口径注记，留痕判定依据
 */
data class Syllable2(
    val raw: String,
    val normalized: String,
    val onset: String,
    val final: String,
    val start: Int,
    val end: Int,
    val afterApostrophe: Boolean,
    val vowelInferred: Boolean,
    val mark: PhonMark2,
    val note: String,
)

/**
 * 整串切分结果。
 *
 * @param syllables 逐音节回执，顺序与原串一致
 * @param segmentCount 产出的音节数（含非法占位片段）
 * @param invalidCount 判 INVALID 的片段数
 * @param apostropheCount 识别到的隔音符个数
 * @param inferredCount 触发 u→ü 推定归一的音节数
 */
data class SplitResult2(
    val syllables: List<Syllable2>,
    val segmentCount: Int,
    val invalidCount: Int,
    val apostropheCount: Int,
    val inferredCount: Int,
)
