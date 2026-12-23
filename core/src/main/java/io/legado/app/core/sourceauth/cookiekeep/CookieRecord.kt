package io.legado.app.core.sourceauth.cookiekeep

/**
 * 单条书源凭据 Cookie 的留存记录（不可变纯数据，纯 JVM，零平台依赖）。
 *
 * 为什么归 core：过期时刻、签发时刻是续期判定的纯输入；是否临期 / 已过期由评估器收口，
 * 本件只做承载，不自带时钟。
 *
 * 〔边界口径〕
 * - [expiresAtMs] 取 [LONG_LIVED]（-1）表示站点未给过期时间，按长期有效处理；
 *   其余值为绝对过期时刻（毫秒），由接线层以 nowMs 同一时间轴传入。
 * - [name] / [domain] 为回查键；空白记录的结构性拦截归评估器。
 * - [issuedAtMs] 为签发时刻；早于评估时刻的越界记录由评估器出非法回执。
 */
data class CookieRecord(
    /** Cookie 名称，回查键，原样保留。 */
    val name: String,
    /** 所属书源域，原样保留，不做归一改写。 */
    val domain: String,
    /** 过期时刻（毫秒）；[LONG_LIVED] 表示无过期、视为长期。 */
    val expiresAtMs: Long,
    /** 签发时刻（毫秒），供留存时长核对。 */
    val issuedAtMs: Long,
) {
    companion object {
        /** 无过期标记：站点未下发 Max-Age / Expires 时用它，区别于「已过期」的负余量。 */
        const val LONG_LIVED: Long = -1L
    }
}
