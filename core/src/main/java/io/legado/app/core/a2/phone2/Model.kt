package io.legado.app.core.a2.phone2

/**
 * 电话号码归一三态标记（包内自声明，不跨包引用）：
 * - PLAIN：数字抽取、国家码 / 分机切分、长度校验直出。
 * - ASSUMED：首尾空白推定剥离，或 00 前缀 / 未识别加号前缀按国家码推定；原值留痕在 raw。
 * - CLAMPED：数字总数越出上限，收口到上限后继续。
 * - INVALID：空串、无数字、含非法字母符号、国内号长度越出合法区间。
 */
enum class Phone2Mark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 非法字符留痕：源串下标与字符本体。
 * 为什么带下标：上层校对链路要能回到原文定位误识别位，只记字符种类无法回源。
 */
data class PhoneIllegalChar2(val index: Int, val ch: Char)

/**
 * 电话归一回执（只读，纯计算产物）。
 *
 * @property raw 输入原文
 * @property countryCode 识别到的国家 / 地区码（不含 + / 00）；null 记无国家码
 * @property nationalNumber 国内号码位（纯数字）；非法态为 null
 * @property extension 分机号（纯数字）；null 记无分机
 * @property masked 尾号掩码串；非法态为 null
 * @property illegalChars 非法字符下标留痕；空列表记无非法字符
 * @property mark 三态标记
 * @property issue 失败 / 推定说明，仅留痕不参与计算
 */
data class PhoneOut2(
    val raw: String,
    val countryCode: String?,
    val nationalNumber: String?,
    val extension: String?,
    val masked: String?,
    val illegalChars: List<PhoneIllegalChar2>,
    val mark: Phone2Mark2,
    val issue: String?,
)
