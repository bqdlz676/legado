package io.legado.app.core.sourceauth.relogin

/**
 * 重新登录会话的失败计数状态（不可变纯数据，纯 JVM，零平台依赖）。
 *
 * 为什么连败与总败分开记：连败决定退避档位与升级提示，总败只用于长期复盘；
 * 成功后连败必须清零，总败是否清零由会话口径决定——本件按「成功即整份复位」处理，
 * 与退避会话的恢复语义保持一致。
 *
 * @param consecutiveFailures 连续失败次数；上次成功之后累计。
 * @param totalFailures 本会话累计失败次数（含连败段）。
 * @param lastBackoffMs 上一次裁决给出的退避时长（毫秒）；首次为 0。
 */
data class ReloginState(
    val consecutiveFailures: Int,
    val totalFailures: Int,
    val lastBackoffMs: Long,
) {
    companion object {
        /** 全新会话：两个计数归零，无上一次退避。 */
        fun fresh(): ReloginState = ReloginState(
            consecutiveFailures = 0,
            totalFailures = 0,
            lastBackoffMs = 0L,
        )
    }
}
