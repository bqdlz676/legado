package io.legado.app.core.a2.mailaddr2

/**
 * 邮件地址归一三态标记（包内自声明，不跨包引用）：
 * - PLAIN：本地部 / 域名拆分与形态校验直出。
 * - ASSUMED：首尾空白推定剥离，或显示名被推定剥离；原值留痕在 raw。
 * - CLAMPED：本地部 / 域名越出长度上限，收口到上限后继续。
 * - INVALID：空串、缺 @、多 @、本地部 / 域名含非法字符或形态非法。
 */
enum class Mail2Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 非法字符留痕：源串下标与字符本体。
 * 为什么带下标：上层校对链路要能回到原文定位误识别位，只记字符种类无法回源。
 */
data class MailIllegalChar2(val index: Int, val ch: Char)

/**
 * 邮件地址回执（只读，纯计算产物）。
 *
 * @property raw 输入原文
 * @property displayName 剥离出的显示名；null 记无显示名
 * @property localPart 本地部（原样保留大小写）；非法态为 null
 * @property domain 域名（原始大小写）；非法态为 null
 * @property lowerDomain 域名小写形态；非法态为 null
 * @property plusTag 本地部是否含 `+` 子标签
 * @property punycode 是否含 `xn--` Punycode 标签（只做形态识别，不查 DNS）
 * @property illegalChars 非法字符下标留痕；空列表记无非法字符
 * @property mark 三态标记
 * @property issue 失败 / 推定说明，仅留痕不参与计算
 */
data class MailOut2(
    val raw: String,
    val displayName: String?,
    val localPart: String?,
    val domain: String?,
    val lowerDomain: String?,
    val plusTag: Boolean,
    val punycode: Boolean,
    val illegalChars: List<MailIllegalChar2>,
    val mark: Mail2Mark2,
    val issue: String?,
)
