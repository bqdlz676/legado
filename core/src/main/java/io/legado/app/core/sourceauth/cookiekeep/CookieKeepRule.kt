package io.legado.app.core.sourceauth.cookiekeep

/**
 * Cookie 留存 / 续期判定规则；构造即校验，非法参数直接拒绝，不在运行期静默放宽。
 * 纯 JVM：参数全部为基础类型，不读系统时钟。
 *
 * @param refreshLeadMs 提前续期窗口（毫秒）：剩余寿命落入 [0, 该窗口] 即判临期，
 *   抢在真正过期前触发续期；窗口不得为负，负窗口会把未临期凭据误报成临期。
 * @param allowLongLived 是否承认无过期记录为长期有效；关闭时无过期记录按数据缺失误判，
 *   保守接线场景可置 false，默认承认。
 */
data class CookieKeepRule(
    val refreshLeadMs: Long,
    val allowLongLived: Boolean,
) {
    init {
        require(refreshLeadMs >= 0) { "refreshLeadMs 不得为负" }
    }

    companion object {
        /** 出厂默认：提前 5 分钟进入续期窗口，承认无过期为长期。 */
        fun default(): CookieKeepRule = CookieKeepRule(
            refreshLeadMs = 300_000L,
            allowLongLived = true,
        )
    }
}
