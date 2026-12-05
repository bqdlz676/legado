package io.legado.app.core.a2.syllable2

/**
 * 英文音节切分三态标记（包内自声明，不跨包引用）。
 *
 * - PLAIN：元音簇成节直出，未启用启发式兜底。
 * - ASSUMED：启用启发式兜底（词首外的 y 作元音、成音节辅音 l/m/n 救节），
 *   切分结果按通行教材口径推定，存在方言 / 词源口径差异时不保证唯一。
 * - CLAMPED：词长超阈值，前缀夹取后再切分，被截尾部留痕。
 * - INVALID：空串、含非字母字符、整词无可识别元音。
 */
enum class SyllMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 音节切分回执。
 *
 * @property word 原始入参串（非法态亦保留原文留痕）
 * @property syllables 切出的音节串；非法态为空列表
 * @property count 音节个数，等于 [syllables] 长度
 * @property mark 三态标记
 * @property issue 失败 / 推定 / 夹取说明，仅留痕不参与计算
 */
data class SyllableOut2(
    val word: String,
    val syllables: List<String>,
    val count: Int,
    val mark: SyllMark2,
    val issue: String?,
)
