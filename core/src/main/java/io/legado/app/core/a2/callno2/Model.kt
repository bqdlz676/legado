package io.legado.app.core.a2.callno2

/**
 * 索书号三态标记（包内自声明，不跨包引用）：
 * - PLAIN：规范索书号，字母段 + 分类号齐全，含卷次 / 分册后缀。
 * - ASSUMED：卷次 / 分册后缀缺失，按无卷次同号挂接；解析仍可用，精度降一档。
 * - CLAMPED：全角字母数字、全角点或变体连字符经钳制后解析成功。
 * - INVALID：空串、无字母段或含非法字符段；非法段下标逐项留痕。
 *
 * 为什么非法段只标注不丢弃：排序时仍要把整条号挂回陈列架位，丢弃字符会让两条
 * 不同号撞成同号；标注下标供上层复核更正。
 */
enum class CallnoMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 一次索书号解析回执。
 * @param letters 分类字母段（归一为大写）
 * @param classInteger 分类号整数部分；null 表示缺
 * @param classFraction 分类号小数段（数字串，保留前导位）；null 表示缺
 * @param cutter 斜线后著者号整数；null 表示缺
 * @param volume 卷次 / 分册后缀原文；null 表示缺
 * @param invalidSegments 非法字符在原串中的 0 基下标
 * @param mark 三态标记
 * @param raw 原始串留痕
 */
data class CallNoRead2(
    val letters: String,
    val classInteger: Int?,
    val classFraction: String?,
    val cutter: Int?,
    val volume: String?,
    val invalidSegments: List<Int>,
    val mark: CallnoMark2,
    val raw: String,
)
