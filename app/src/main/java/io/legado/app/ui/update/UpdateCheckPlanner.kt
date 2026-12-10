package io.legado.app.ui.update

/**
 * 更新检查间隔与跳过版本裁决器 · 纯函数（无状态、无平台依赖，普通 JVM 单测可直调）。
 *
 * 为什么存在：[UpdateCheckState] 只钉出口形状与阈值；本件把可计算规则收成一组无状态纯函数——
 * 先过输入校验闸门，再按「失败上限 → 退避窗口 → 强制更新 → 已忽略版本 → 节流间隔」的固定
 * 次序裁决本轮提示去向。同一输入两次调用逐字段一致：不读时钟、不用随机数、不持有可变累积态，
 * 也不发起网络请求；候选是否高于本机由外部比较层给出布尔结果，本件不重复做版本串比较。
 *
 * 边界口径：任一校验闸门不过即整批拒绝，不落半批、不出降级默认空态；拒绝态回带原因码与人读
 * 说明，改输入后可直接重试。首查（无上次检查记录）按「不被节流抑制」的确定序放行，不靠 `null`
 * 兜底。
 *
 * 〔裁决次序〕校验拒绝优先于业务跳过；业务闸门口序固定为：
 * ① 连续失败达上限 → 不再自动检查；② 失败后仍在退避窗口 → 延后重试；③ 强制更新 → 直接提示，
 * 忽略集与节流间隔均不压制；④ 候选版本已被忽略 → 不再提示；⑤ 距上次检查不足间隔 → 本轮不
 * 重复检查；⑥ 其余情形提示普通可升级。失败上限与退避窗口是链路保护闸，强制更新不绕过二者。
 */
object UpdateCheckPlanner {

    /**
     * 纯函数裁决：检查上下文 → 提示 / 跳过 / 拒绝三族出口；不碰平台、网络、时钟与持久化。
     *
     * @param lastCheckedAtMs 上次成功检查时刻（epoch 毫秒）；[UpdateCheckLimits.NEVER_CHECKED_AT]
     *        表示尚无检查记录，按首查确定序放行节流闸。
     * @param currentMs 当前时刻（epoch 毫秒，调用方注入）。
     * @param intervalMs 节流间隔（毫秒）；< 0 拒绝，0 表示不节流。
     * @param forceUpdate 是否强制更新；为真时忽略集与节流间隔不压制，但失败上限与退避仍生效。
     * @param candidateVersionName 候选版本串；去空白后为空整批拒绝。
     * @param ignoredVersions 已忽略版本集；按去空白后精确匹配，大小写敏感。
     * @param consecutiveFailures 连续检查失败次数；< 0 拒绝。
     * @param failedAtMs 上次失败时刻（epoch 毫秒）；[UpdateCheckLimits.NEVER_CHECKED_AT] 表示
     *        尚无失败记录。
     * @param backoffMs 失败后退避窗口（毫秒）；< 0 拒绝，0 表示失败后不等待。
     * @param failureCap 连续失败上限；< 0 拒绝，0 表示不计失败上限。
     * @return 三族 sealed 出口之一；永不返回 `null`。
     */
    fun plan(
        lastCheckedAtMs: Long,
        currentMs: Long,
        intervalMs: Long,
        forceUpdate: Boolean,
        candidateVersionName: String,
        ignoredVersions: Set<String>,
        consecutiveFailures: Int,
        failedAtMs: Long,
        backoffMs: Long,
        failureCap: Int,
    ): UpdateCheckState {
        // 闸门①：间隔为负。间隔是节流闸的合法口径基底，负值属输入错误，整批拒绝。
        if (intervalMs < 0L) {
            return UpdateCheckState.Rejected(
                reason = UpdateCheckRejectReason.INVALID_INTERVAL,
                message = "节流间隔为负：$intervalMs 毫秒；间隔必须 ≥ 0，0 表示不节流",
            )
        }

        // 闸门②：候选版本号空白。无版本可裁决，拒绝进入忽略 / 节流任何下游闸门。
        val normalizedCandidate = candidateVersionName.trim()
        if (normalizedCandidate.isEmpty()) {
            return UpdateCheckState.Rejected(
                reason = UpdateCheckRejectReason.BLANK_VERSION,
                message = "候选版本号去空白后为空：无版本可裁决",
            )
        }

        // 闸门③：时钟回拨。当前毫秒早于上次检查毫秒，时间轴被反转， elapsed 口径不可信。
        if (lastCheckedAtMs != UpdateCheckLimits.NEVER_CHECKED_AT &&
            currentMs < lastCheckedAtMs
        ) {
            return UpdateCheckState.Rejected(
                reason = UpdateCheckRejectReason.CLOCK_ROLLBACK,
                message = "时钟回拨：当前 $currentMs 毫秒早于上次检查 $lastCheckedAtMs 毫秒",
            )
        }

        // 闸门④：失败计数为负。失败计数从 0 起算，负值属输入错误。
        if (consecutiveFailures < 0) {
            return UpdateCheckState.Rejected(
                reason = UpdateCheckRejectReason.INVALID_FAILURE_COUNT,
                message = "连续失败次数为负：$consecutiveFailures；失败次数必须 ≥ 0",
            )
        }

        // 闸门⑤：失败上限为负。上限口径必须 ≥ 0，负值属输入错误。
        if (failureCap < 0) {
            return UpdateCheckState.Rejected(
                reason = UpdateCheckRejectReason.INVALID_FAILURE_CAP,
                message = "失败上限为负：$failureCap；上限必须 ≥ 0，0 表示不计失败上限",
            )
        }

        // 闸门⑥：退避窗口为负。退避窗口是失败后等待口径的基底，负值属输入错误。
        if (backoffMs < 0L) {
            return UpdateCheckState.Rejected(
                reason = UpdateCheckRejectReason.INVALID_BACKOFF_WINDOW,
                message = "退避窗口为负：$backoffMs 毫秒；退避窗口必须 ≥ 0",
            )
        }

        // 业务闸①：连续失败达上限。链路保护闸优先于提示口径，强制更新也不绕过。
        if (failureCap > 0 && consecutiveFailures >= failureCap) {
            return UpdateCheckState.SkipSilently(UpdateSkipReason.FAILURE_CAPPED)
        }

        // 业务闸②：失败后仍在退避窗口内。无失败记录或失败次数为 0 时不启用退避。
        if (consecutiveFailures > 0 && failedAtMs != UpdateCheckLimits.NEVER_CHECKED_AT &&
            currentMs - failedAtMs < backoffMs
        ) {
            return UpdateCheckState.SkipSilently(UpdateSkipReason.BACKOFF_ACTIVE)
        }

        // 业务闸③：强制更新。忽略集与节流间隔均不压制；版本串原样回带。
        if (forceUpdate) {
            return UpdateCheckState.PromptUpdate(
                versionName = normalizedCandidate,
                reason = UpdatePromptReason.FORCED_UPDATE,
            )
        }

        // 业务闸④：候选版本已被忽略。按去空白后精确匹配，命中则不再提示。
        val ignored = ignoredVersions.any { ignored ->
            ignored.trim() == normalizedCandidate
        }
        if (ignored) {
            return UpdateCheckState.SkipSilently(UpdateSkipReason.IGNORED_VERSION)
        }

        // 业务闸⑤：节流间隔内。首查无上次记录不进入本闸；已过间隔才放行。
        if (lastCheckedAtMs != UpdateCheckLimits.NEVER_CHECKED_AT &&
            currentMs - lastCheckedAtMs < intervalMs
        ) {
            return UpdateCheckState.SkipSilently(UpdateSkipReason.RECENTLY_CHECKED)
        }

        // 业务闸⑥：通过全部闸门，普通可升级。
        return UpdateCheckState.PromptUpdate(
            versionName = normalizedCandidate,
            reason = UpdatePromptReason.NEW_VERSION_AVAILABLE,
        )
    }
}
