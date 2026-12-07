package io.legado.app.core.thememaplite.token

/**
 * 回退解析结果：命中槽位、来源槽位、跨级跳数与是否走过父级回退。
 *
 * [source] 为实际取色的祖先槽；[hops] 为从请求槽到来源槽跨过的父级数
 * （自身命中 = 0）。[fromDefault] 表示父链全部缺色、最终取字面兜底色。
 */
data class ResolvedToken(
    val token: SemanticToken,
    val argb: Int,
    val source: SemanticToken?,
    val hops: Int,
    val fellBack: Boolean,
    val fromDefault: Boolean,
)

/**
 * 缺令牌回退父级内核：沿枚举父链就近取首个有值槽。
 *
 * 为什么链上跳数要留痕：上层展示 / 审计需要区分「本槽配了次文墨色」与
 * 「次文缺色借了主文」；不留痕就无法追溯色值来源。
 * 纯函数：同表同槽两次解析逐字段一致；不读时钟、不持可变状态。
 */
object TokenFallback {

    /**
     * 沿父链解析；链上全无命中返回 null，由门面决定是否落字面兜底色。
     */
    fun resolve(token: SemanticToken, table: TokenArgbTable): ResolvedToken? {
        val chain = token.fallbackChain()
        chain.forEachIndexed { index, ancestor ->
            val color = table.colorOf(ancestor)
            if (color != null) {
                return ResolvedToken(
                    token = token,
                    argb = color,
                    source = ancestor,
                    hops = index,
                    fellBack = index > 0,
                    fromDefault = false,
                )
            }
        }
        return null
    }

    /** 链长（含自身）；供门面记录默认兜底时的跨级深度。 */
    fun chainLength(token: SemanticToken): Int = token.fallbackChain().size
}
