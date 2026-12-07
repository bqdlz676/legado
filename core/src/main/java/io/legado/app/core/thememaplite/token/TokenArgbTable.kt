package io.legado.app.core.thememaplite.token

/**
 * 令牌 → ARGB 色值只读表：纯 JVM 整数色值，不引平台 Color。
 *
 * 为什么只读快照：色表由上层装配一次，解析层只查不改；可变 Map 外泄会让回退链
 * 在中途被改值，同输入两次解析结果不一致。
 *
 * 色值口径：Int 0xAARRGGBB；入参高位脏位先按四字节掩码清掉，通道读数稳定。
 */
data class TokenArgbTable(val entries: Map<SemanticToken, Int>) {

    /** 槽位是否已配色；缺色不等于透明，回退链继续向上找。 */
    fun has(token: SemanticToken): Boolean = entries.containsKey(token)

    /** 直查本槽色值；缺槽返回 null，不就近猜邻槽。 */
    fun colorOf(token: SemanticToken): Int? = entries[token]

    /** 已配槽位数；供画像与测试回源。 */
    fun size(): Int = entries.size

    companion object {
        /** 四字节掩码：全 1 位，清掉 Int 高位脏位只留 A/R/G/B；-1 是合法常量表达式。 */
        private const val ARGB_MASK: Int = -1

        /** 装配入口：成对入参，逐枚掩码后入不可变 Map。 */
        fun of(vararg pairs: Pair<SemanticToken, Int>): TokenArgbTable =
            TokenArgbTable(pairs.associate { (key, value) -> key to (value and ARGB_MASK) })

        /** 空表：所有令牌都走父链 / 默认兜底，不抛空指针。 */
        fun empty(): TokenArgbTable = TokenArgbTable(emptyMap())
    }
}
