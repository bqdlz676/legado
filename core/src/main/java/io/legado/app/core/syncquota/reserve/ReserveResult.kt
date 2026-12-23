package io.legado.app.core.syncquota.reserve

/**
 * 预占操作回执（sealed）：覆盖三段推进与异常分支。
 * 重复提交幂等：已 Committed 的凭证再次提交返回 [AlreadyCommitted]，台账不变。
 */
sealed class ReserveResult {

    /** 预占成功：[token] 进入 Held。 */
    data class Held(val token: ReserveToken) : ReserveResult()

    /** 提交成功：[token] 转为 Committed。 */
    data class Committed(val token: ReserveToken) : ReserveResult()

    /** 重复提交：凭证已是 Committed，幂等返回，台账与用量不变。 */
    data class AlreadyCommitted(val token: ReserveToken) : ReserveResult()

    /** 主动释放成功：[token] 转为 Released，额度退回。 */
    data class Released(val token: ReserveToken) : ReserveResult()

    /** 超时回收：[token] 转为 Expired；由巡检或提交时拦截推进。 */
    data class Expired(val token: ReserveToken) : ReserveResult()

    /** 凭证不存在或状态已终结：[tokenId] 未命中，[reason] 说明原因。 */
    data class NotFound(val tokenId: String, val reason: String) : ReserveResult()
}
