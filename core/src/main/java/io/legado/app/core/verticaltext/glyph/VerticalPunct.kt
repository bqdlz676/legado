package io.legado.app.core.verticaltext.glyph

/**
 * 全角标点到竖排等价形的映射。
 * 横排开括号/逗号在竖排中需换成立式位形；无映射的字符原样返回，不丢字。
 */
object VerticalPunct {

    private val map = mapOf(
        0xFF0C to 0x3001, // ，→、：横排逗号竖排取顿号位形
        0xFF08 to 0xFE35, // （→︵：开括号转立式上弧
        0xFF09 to 0xFE36, // ）→︶：闭括号转立式下弧
        0x300C to 0xFE41, // 「→﹁：左角括号转竖排高位形
        0x300D to 0xFE42  // 」→﹂：右角括号转竖排低位形
    )

    fun map(cp: Int): Int = map[cp] ?: cp // 无映射原样返回，保证字形不被吞
}
