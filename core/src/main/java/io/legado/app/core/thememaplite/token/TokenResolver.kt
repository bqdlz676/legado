package io.legado.app.core.thememaplite.token

/**
 * 令牌解析门面：父链回退 + 字面兜底色收口，出参只读回执。
 *
 * 分工：父链查找归 [TokenFallback]，本件只补「链上全无命中」这一支——
 * 此时取上层给定的默认 ARGB，来源记 null、fromDefault 留痕；绝不返回 0 透明色冒充配好。
 */
object TokenResolver {

    /**
     * 解析单槽：先父链，后默认；[defaultArgb] 由上层按模式给兜底套色。
     */
    fun resolve(token: SemanticToken, table: TokenArgbTable, defaultArgb: Int): ResolvedToken {
        TokenFallback.resolve(token, table)?.let { return it }
        return ResolvedToken(
            token = token,
            argb = defaultArgb and -1,
            source = null,
            hops = TokenFallback.chainLength(token),
            fellBack = true,
            fromDefault = true,
        )
    }

    /** 批量解析：次序与入参一致；逐枚独立回退，互不影响。 */
    fun resolveAll(
        tokens: List<SemanticToken>,
        table: TokenArgbTable,
        defaultArgb: Int,
    ): List<ResolvedToken> = tokens.map { resolve(it, table, defaultArgb) }

    /** 解析留痕：请求数、直命中数、父级回退数、落字面默认数，供画像回源。 */
    data class TokenTrace(
        val requested: Int,
        val directHits: Int,
        val fallbackHits: Int,
        val defaultUsed: Int,
    )

    /** 由一批解析结果汇总留痕；空序列全 0。 */
    fun trace(results: List<ResolvedToken>): TokenTrace = TokenTrace(
        requested = results.size,
        directHits = results.count { !it.fellBack },
        fallbackHits = results.count { it.fellBack && !it.fromDefault },
        defaultUsed = results.count { it.fromDefault },
    )
}
