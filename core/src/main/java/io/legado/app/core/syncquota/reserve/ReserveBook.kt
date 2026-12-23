package io.legado.app.core.syncquota.reserve

/**
 * 预占台账：预占-提交-释放三段机；超时预占由 sweepExpired 自动回收；提交幂等。
 * 纯 JVM 纯函数：时刻一律 nowMs 入参；台账不可变，每次操作返回新台账 + 回执。
 */
class ReserveBook private constructor(
    private val tokens: Map<String, ReserveToken>,
) {
    /** 按 ID 取凭证；未命中返回 null，调用方按 NotFound 回执处理。 */
    fun tokenOf(tokenId: String): ReserveToken? = tokens[tokenId]

    /** 当前 Held 中预占条数合计；已提交 / 释放 / 过期不计入占用。 */
    fun heldCount(kind: String? = null): Int = tokens.values
        .filter { it.state == ReserveState.Held && (kind == null || it.kind == kind) }
        .sumOf { it.count }

    /**
     * 预占：登记一条 Held 凭证。
     *
     * @param tokenId 调用方提供的唯一标识；重复 ID 视为冲突拒绝。
     * @param kind 计量类型短名。
     * @param count 预占条数；必须为正。
     * @param nowMs 当前时刻（毫秒）；不得为负。
     * @param ttlMs 预占有效期（毫秒）；必须为正。
     */
    fun hold(
        tokenId: String,
        kind: String,
        count: Int,
        nowMs: Long,
        ttlMs: Long,
    ): Pair<ReserveBook, ReserveResult> {
        require(tokenId.isNotEmpty()) { "tokenId 不得为空" }
        require(count > 0) { "count 必须为正，实际 $count" }
        require(nowMs >= 0) { "nowMs 不得为负" }
        require(ttlMs > 0) { "ttlMs 必须为正，实际 $ttlMs" }
        if (tokens.containsKey(tokenId)) {
            return this to ReserveResult.NotFound(tokenId, "预占标识已存在")
        }
        val token = ReserveToken(
            tokenId = tokenId,
            kind = kind,
            count = count,
            createdAtMs = nowMs,
            expiresAtMs = nowMs + ttlMs,
            state = ReserveState.Held,
        )
        return ReserveBook(tokens + (tokenId to token)) to ReserveResult.Held(token)
    }

    /**
     * 提交：Held → Committed；已是 Committed 幂等返回；已释放 / 过期不可再提交。
     * 提交时刻已过期的 Held 不补提交，先回收留痕，避免超时预占被追认转正。
     */
    fun commit(tokenId: String, nowMs: Long): Pair<ReserveBook, ReserveResult> {
        val token = tokens[tokenId] ?: return this to ReserveResult.NotFound(tokenId, "凭证不存在")
        return when (token.state) {
            ReserveState.Committed -> this to ReserveResult.AlreadyCommitted(token)
            ReserveState.Held -> {
                if (token.isExpired(nowMs)) {
                    val expired = token.transition(ReserveState.Expired)
                    ReserveBook(tokens + (tokenId to expired)) to ReserveResult.Expired(expired)
                } else {
                    val next = token.transition(ReserveState.Committed)
                    ReserveBook(tokens + (tokenId to next)) to ReserveResult.Committed(next)
                }
            }
            ReserveState.Released -> this to ReserveResult.NotFound(tokenId, "凭证已释放，不可提交")
            ReserveState.Expired -> this to ReserveResult.NotFound(tokenId, "凭证已超时回收，不可提交")
        }
    }

    /** 主动释放：Held → Released；非 Held 不可释放（已终结状态不回退）；过期 Held 先回收。 */
    fun release(tokenId: String, nowMs: Long): Pair<ReserveBook, ReserveResult> {
        val token = tokens[tokenId] ?: return this to ReserveResult.NotFound(tokenId, "凭证不存在")
        if (token.state != ReserveState.Held) {
            return this to ReserveResult.NotFound(tokenId, "当前状态 ${token.state} 不可释放")
        }
        if (token.isExpired(nowMs)) {
            val expired = token.transition(ReserveState.Expired)
            return ReserveBook(tokens + (tokenId to expired)) to ReserveResult.Expired(expired)
        }
        val next = token.transition(ReserveState.Released)
        return ReserveBook(tokens + (tokenId to next)) to ReserveResult.Released(next)
    }

    /**
     * 超时回收：把所有到期 Held 凭证批量转 Expired。
     * 为什么批量而不是逐次提交时判：回收是后台巡检动作，一次扫描出清，避免过期凭证长期挂在 Held 占用额度。
     *
     * @return 新台账 + 被回收凭证列表（未到期或已终结的不在列表内）。
     */
    fun sweepExpired(nowMs: Long): Pair<ReserveBook, List<ReserveToken>> {
        val expired = tokens.values.filter { it.state == ReserveState.Held && it.isExpired(nowMs) }
        if (expired.isEmpty()) return this to emptyList()
        val replacements = expired.associate { it.tokenId to it.transition(ReserveState.Expired) }
        return ReserveBook(tokens + replacements) to expired.map { it.copy(state = ReserveState.Expired) }
    }

    companion object {
        /** 空台账：无凭证，作为初始态。 */
        fun empty(): ReserveBook = ReserveBook(emptyMap())
    }
}
