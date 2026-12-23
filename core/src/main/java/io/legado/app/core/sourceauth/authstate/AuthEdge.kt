package io.legado.app.core.sourceauth.authstate

/**
 * 登录态合法迁移边表；纯数据 + 纯查询，纯 JVM。
 *
 * 为什么边表显式枚举而不是代码里 if 串：四态 × 六事件共 24 个二元组合，
 * 合法边只有十条；集中成表后，非法跳转的判定口径唯一，后续加态 / 加事件只改本表。
 */
object AuthEdge {

    /**
     * 一条合法迁移边：[from] 态收到 [event] 事件后允许落到 [to] 态。
     *
     * @param from 迁移前状态
     * @param event 触发事件
     * @param to 迁移后状态
     */
    data class Edge(
        val from: AuthState,
        val event: AuthEvent,
        val to: AuthState,
    )

    /**
     * 全部合法边（入表顺序即文档顺序，不做去重重排）。
     *
     * 口径说明：
     * - 已登录态重复收到登录事件不构成迁移（无自环），按非法跳转拒绝；
     * - 验证码态只能由「弹出验证码」进入，提交验证码只能在验证码态受理；
     * - 过期态可重新登录或续期回到已登录，两条边并列保留。
     */
    val ALLOWED: List<Edge> = listOf(
        Edge(AuthState.NOT_LOGGED_IN, AuthEvent.LOGIN, AuthState.LOGGED_IN),
        Edge(AuthState.NOT_LOGGED_IN, AuthEvent.CAPTCHA_CHALLENGE, AuthState.CAPTCHA_REQUIRED),
        Edge(AuthState.LOGGED_IN, AuthEvent.SESSION_EXPIRE, AuthState.EXPIRED),
        Edge(AuthState.LOGGED_IN, AuthEvent.CAPTCHA_CHALLENGE, AuthState.CAPTCHA_REQUIRED),
        Edge(AuthState.LOGGED_IN, AuthEvent.LOGOUT, AuthState.NOT_LOGGED_IN),
        Edge(AuthState.EXPIRED, AuthEvent.LOGIN, AuthState.LOGGED_IN),
        Edge(AuthState.EXPIRED, AuthEvent.SESSION_REFRESH, AuthState.LOGGED_IN),
        Edge(AuthState.EXPIRED, AuthEvent.CAPTCHA_CHALLENGE, AuthState.CAPTCHA_REQUIRED),
        Edge(AuthState.CAPTCHA_REQUIRED, AuthEvent.RESOLVE_CAPTCHA, AuthState.LOGGED_IN),
        Edge(AuthState.CAPTCHA_REQUIRED, AuthEvent.LOGOUT, AuthState.NOT_LOGGED_IN),
    )

    /**
     * 查表：给定当前态与事件，返回允许落到的目标态；表内无边返回 null。
     *
     * 为什么返回 null 而不是抛异常：调用方要把「非法跳转」留痕成回执，
     * 异常会打断批量迁移流程；null 由状态机统一转成拒绝回执。
     */
    fun targetOf(from: AuthState, event: AuthEvent): AuthState? =
        ALLOWED.firstOrNull { it.from == from && it.event == event }?.to
}
