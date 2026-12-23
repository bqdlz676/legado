package io.legado.app.core.fontsubset.charset

/**
 * 代理对合并保护：复核 token 序列里码位是否成对完整、是否落在合法域（纯 JVM）。
 *
 * 〔为什么单独成件〕提取件负责合成，保护件负责复核；两层分开便于单测反例回源：
 * 合成漏判 / 半符混进码位表的问题在保护件边界暴露，而不是沉到子集切分阶段才发现。
 *
 * 〔规则〕
 *  - 孤立半符按原次序索引登记进破损清单；码位越出 [MIN_CODEPOINT, MAX_CODEPOINT] 同样记破损。
 *  - 保护件不改写字面量，只出复核回执；修复（删半符 / 补代理）归上层编码修复链路。
 */
object CharsetProtect {

    /**
     * 复核回执（不可变）。
     *
     * @property validTokens 通过复核的 token，保持原次序。
     * @property brokenIndexes 破损单元在原序列中的下标，升序。
     * @property intact 是否无破损；为真时 [brokenIndexes] 为空。
     */
    data class ProtectReport(
        val validTokens: List<CharToken>,
        val brokenIndexes: List<Int>,
        val intact: Boolean,
    )

    /** 复核 token 序列；任一单元畸形或越界即列入破损清单。 */
    fun protect(tokens: List<CharToken>): ProtectReport {
        val broken = mutableListOf<Int>()
        val valid = mutableListOf<CharToken>()
        tokens.forEachIndexed { index, token ->
            val outOfDomain = !token.isolatedHalf && !inDomain(token.codepoint)
            if (token.isolatedHalf || outOfDomain) broken += index else valid += token
        }
        return ProtectReport(validTokens = valid, brokenIndexes = broken, intact = broken.isEmpty())
    }

    /** 校验一个码位是否落在合法 Unicode 域；越界值在切分前应被剔除。 */
    fun inDomain(codepoint: Int): Boolean = codepoint in MIN_CODEPOINT..MAX_CODEPOINT
}
