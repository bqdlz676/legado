package io.legado.app.core.syncquota.reserve

/**
 * 预占凭证（不可变）：标识一次预占会话，三段状态推进时整体替换。
 *
 * @param tokenId 预占标识；由调用方传入（本层不生成随机 ID，纯计算无随机源）。
 * @param kind 计量类型短名；与配额层口径对齐，本层只做字符串透传。
 * @param count 预占条数；必须为正。
 * @param createdAtMs 预占时刻（毫秒）；调用方入参，不读系统钟。
 * @param expiresAtMs 到期时刻（毫秒）；由 createdAtMs + ttlMs 派生。
 * @param state 当前三段状态。
 */
data class ReserveToken(
    val tokenId: String,
    val kind: String,
    val count: Int,
    val createdAtMs: Long,
    val expiresAtMs: Long,
    val state: ReserveState,
) {
    /** 是否已到期：当前时刻不早于到期时刻即回收；边界时刻算到期，避免临界预占长期挂账。 */
    fun isExpired(nowMs: Long): Boolean = nowMs >= expiresAtMs

    /** 派生新状态副本；状态推进只走台账，不就地改。 */
    fun transition(next: ReserveState): ReserveToken = copy(state = next)
}
