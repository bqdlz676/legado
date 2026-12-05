package io.legado.app.ui.account

/**
 * 账号登录态 × 本地数据迁移提示纯函数规划器（功能内核，零 android / androidx import）。
 *
 * 裁决输入四元组加令牌：登录态 [AuthLoginState]、本地条目数 [Int]、迁移阶段
 * [MigrationPhase]、已迁移标记 [Boolean]，外加会话令牌串；输出封闭的
 * [AccountAuthDecision]，不做 IO、不发起网络、不读时钟、不起线程、不持有界面类型。
 * 迁移执行、弹窗与落写由后置接线层完成，本件只出裁决。
 *
 * 判定顺序（确定序，闸闸相扣，前闸不过不进后闸）：
 * 1. 登录态未知 → 拒绝，不进入迁移分支；
 * 2. 未登录 → 拒绝，未登录不触发迁移；
 * 3. 登录失败 → 拒绝，本地条目数与已迁移标记原样回带，不破坏；
 * 4. 令牌去空白为空 → 拒绝，会话不可用；
 * 5. 迁移进行中 → 禁止重复触发；
 * 6. 已迁移标记为真或阶段 DONE → 不再重复提示；
 * 7. 条目数为负 → 拒绝，非法本地库口径；
 * 8. 条目数为 0 → 本地空库，无数据可迁；
 * 9. 条目数超上限 → 拒绝，不截断不静默降级；
 * 10. 成立态按条目量分档出提示。
 *
 * 纯度承诺：同一输入两次调用结论逐项一致；不抛运行时异常；不就地改动入参；
 * 边界一律走 sealed 出口，禁 `null`、禁默认值兜底、禁静默降级。
 */
object AccountAuthPlanner {

    /**
     * 裁决主入口：登录态 + 本地条目数 + 迁移阶段 + 已迁移标记 + 令牌 → 封闭结论。
     *
     * @param loginState 当前账号登录态
     * @param localEntryCount 本地条目数；负数值进非法口径拒绝
     * @param phase 当前迁移阶段
     * @param migratedAlready 本地数据是否已迁移标记
     * @param token 会话令牌串；去空白后为空进令牌拒绝
     */
    fun decide(
        loginState: AuthLoginState,
        localEntryCount: Int,
        phase: MigrationPhase,
        migratedAlready: Boolean,
        token: String,
    ): AccountAuthDecision {
        when (loginState) {
            AuthLoginState.UNKNOWN -> return reject(
                AuthRejectReason.LOGIN_STATE_UNKNOWN,
                "登录态未知：会话未回读，不能判定是否可迁移",
                localEntryCount,
                migratedAlready,
            )
            AuthLoginState.NOT_LOGGED_IN -> return reject(
                AuthRejectReason.NOT_LOGGED_IN,
                "未登录：未登录不触发本地数据迁移",
                localEntryCount,
                migratedAlready,
            )
            AuthLoginState.LOGIN_FAILED -> return reject(
                AuthRejectReason.LOGIN_FAILED_CONFLICT,
                "登录失败：本地条目数与已迁移标记原样保留，待上层裁决",
                localEntryCount,
                migratedAlready,
            )
            AuthLoginState.LOGGED_IN -> Unit
        }

        if (token.isBlank()) {
            return reject(
                AuthRejectReason.EMPTY_TOKEN,
                "令牌为空：已登录态下会话令牌去空白后为空，会话不可用",
                localEntryCount,
                migratedAlready,
            )
        }

        if (phase == MigrationPhase.IN_PROGRESS) {
            return AccountAuthDecision.MigrationRunning
        }

        // 条目数超上限先于「已迁移」闸：超上限整批拒绝并原样保留本地已迁移标记，不被已迁移态短路。
        if (localEntryCount > AccountAuthLimits.MAX_ENTRIES) {
            return reject(
                AuthRejectReason.ENTRY_COUNT_OVER_CAP,
                "本地条目数 $localEntryCount 超过上限 ${AccountAuthLimits.MAX_ENTRIES}，不截断不静默降级",
                localEntryCount,
                migratedAlready,
            )
        }

        if (migratedAlready || phase == MigrationPhase.DONE) {
            return AccountAuthDecision.AlreadyMigrated
        }

        if (localEntryCount < 0) {
            return reject(
                AuthRejectReason.INVALID_ENTRY_COUNT,
                "本地条目数为负（$localEntryCount），不是合法本地库口径",
                localEntryCount,
                migratedAlready,
            )
        }

        if (localEntryCount == 0) {
            return AccountAuthDecision.NoLocalData
        }

        val tier = tierFor(localEntryCount)
        return AccountAuthDecision.PromptMigration(
            tier = tier,
            entryCount = localEntryCount,
            note = "已登录且本地条目在档，按 $localEntryCount 条归 ${tier.name} 档迁移提示",
        )
    }

    /** 按条目量分档：少量 / 中等 / 大量；界值集中在 [AccountAuthLimits]。 */
    private fun tierFor(count: Int): PromptTier = when {
        count <= AccountAuthLimits.SMALL_MAX -> PromptTier.SMALL
        count <= AccountAuthLimits.MEDIUM_MAX -> PromptTier.MEDIUM
        else -> PromptTier.LARGE
    }

    /** 拒绝结论装配：本地标记只读回带，裁决层不改写。 */
    private fun reject(
        reason: AuthRejectReason,
        message: String,
        retainedEntryCount: Int,
        retainedMigrated: Boolean,
    ): AccountAuthDecision.Rejected = AccountAuthDecision.Rejected(
        reason = reason,
        message = message,
        retainedEntryCount = retainedEntryCount,
        retainedMigrated = retainedMigrated,
    )
}
