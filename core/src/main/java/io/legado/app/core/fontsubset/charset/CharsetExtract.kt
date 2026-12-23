package io.legado.app.core.fontsubset.charset

import java.lang.Character

/**
 * 正文取字符集：把正文拆成逐码位 token 序列（纯 JVM，不读 IO / 时钟 / 随机）。
 *
 * 〔规则〕
 *  - 遍历按 UTF-16 代理对整体判定：高位代理必须配随后低位代理才合成一个 astral 码位；
 *    孤立高 / 低代理记 [CharToken.isolatedHalf]，不拆半个代理对冒充完整字。
 *  - 本件不做编码探测、不做繁简 / 异体归一；那是上层导入与词典层职责，本件只出码位序列。
 *  - 空串返回空表；任何残缺输入都落 token 留痕，不抛异常。
 */
object CharsetExtract {

    /**
     * 解析整段正文为 token 序列，次序与正文一致。
     *
     * @param text 待取字符集的正文；可含中日韩、扩展区字、emoji、标点、拉丁字母。
     */
    fun extract(text: String): List<CharToken> {
        val tokens = mutableListOf<CharToken>()
        var i = 0
        // 下标 i 走 UTF-16 单元；遇到高位代理时先看后继是否低位代理，成对才前进两格。
        while (i < text.length) {
            val unit = text[i]
            when {
                unit.isHighSurrogate() -> {
                    if (i + 1 < text.length && text[i + 1].isLowSurrogate()) {
                        val cp = Character.toCodePoint(unit, text[i + 1])
                        tokens += CharToken(cp, astral = true, isolatedHalf = false)
                        i += 2
                    } else {
                        // 孤立高位代理：后继不是低位代理，半符留痕，不合成码位。
                        tokens += CharToken(CharToken.BROKEN, astral = false, isolatedHalf = true)
                        i += 1
                    }
                }
                unit.isLowSurrogate() -> {
                    // 孤立低位代理：前面没有高位代理，半符留痕。
                    tokens += CharToken(CharToken.BROKEN, astral = false, isolatedHalf = true)
                    i += 1
                }
                else -> {
                    tokens += CharToken(unit.code, astral = false, isolatedHalf = false)
                    i += 1
                }
            }
        }
        return tokens
    }

    /** 码位是否落在 astral 平面（≥ U+10000）；代理对合成结果据此标记。 */
    fun isAstral(codepoint: Int): Boolean = codepoint >= 0x10000
}
