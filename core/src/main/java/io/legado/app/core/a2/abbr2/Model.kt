package io.legado.app.core.a2.abbr2

/**
 * 缩写归一三态标记（包内自声明，不跨包引用）。
 *
 * - PLAIN：内建表唯一命中，归一展开直出。
 * - ASSUMED：内建表多解命中（歧义缩写），保留全部候选双解标注，不取一弃一。
 * - CLAMPED：原串超长，前缀夹取后再归一；夹取覆盖其余命中态。
 * - INVALID：空串、含非法字符、折叠后为空、表内未收录。
 */
enum class AbbrMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 缩写归一回执。
 *
 * @property raw 原始入参串（非法态亦保留原文留痕）
 * @property canonical 首选展开；歧义与非法态为 null
 * @property expansions 全部候选展开；唯一解时长度为 1
 * @property mark 三态标记
 * @property issue 失败 / 歧义 / 夹取说明，仅留痕不参与计算
 */
data class AbbrOut2(
    val raw: String,
    val canonical: String?,
    val expansions: List<String>,
    val mark: AbbrMark2,
    val issue: String?,
)
