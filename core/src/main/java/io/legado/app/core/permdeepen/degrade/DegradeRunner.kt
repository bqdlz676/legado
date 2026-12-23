package io.legado.app.core.permdeepen.degrade

/**
 * 降级裁决入口：主能力不可用时按链条预置顺序逐条退让，首条可用退路承接；
 * 全链失败给最终兜底说明，每一步都留痕。
 *
 * 〔口径〕
 * 1. 退路次序严格按 [DegradeChain.routes] 下标走，靠前先试，不按枚举声明序；
 * 2. 可用性由调用方以 [availability] 注入（`true` 可用，其余含未登记按不可用收口）；
 * 3. 首条可用退路承接成功，后续步长不再裁决，留痕标「未尝试」；
 * 4. 全链不可用：`succeeded=false`、选中退路 `null`，兜底说明空白时回落默认句；
 * 5. 纯函数：同一链条 / 可用性两次裁决逐字段一致；不联网、不读时钟、不持随机源。
 */
object DegradeRunner {

    /** 全链失败且调用方未给说明时的兜底句；保证回执文案恒非空。 */
    private const val DEFAULT_FALLBACK: String = "全部退路均不可用，本功能暂不可用。"

    /**
     * 跑一轮降级裁决。
     *
     * @param chain 主能力 + 预置退路顺序；空链条直接落兜底说明
     * @param availability 各退路当前是否可用；未登记的退路按不可用处理
     * @param fallbackNote 全链失败时的兜底说明；空白回落默认句
     * @param nowMs 裁决时刻戳，由调用方注入；本包不读系统时钟
     */
    fun run(
        chain: DegradeChain,
        availability: Map<DegradeRoute, Boolean>,
        fallbackNote: String,
        nowMs: Long,
    ): DegradeOutcome {
        if (chain.routes.isEmpty()) {
            // 空链条：无退路可走，留痕空表，兜底说明独立收口。
            return DegradeOutcome(
                primary = chain.primary,
                succeeded = false,
                chosenRoute = null,
                traces = emptyList(),
                fallbackNote = fallbackNote.trim().ifBlank { DEFAULT_FALLBACK },
                atMs = nowMs,
            )
        }

        val traces = mutableListOf<DegradeStepTrace>()
        var chosen: DegradeRoute? = null
        var chained = false

        chain.routes.forEachIndexed { index, route ->
            if (chained) {
                // 前置退路已承接：后续步长不进裁决，留痕标未尝试，顺序仍补齐到链尾。
                traces += DegradeStepTrace(
                    stepIndex = index,
                    route = route,
                    attempted = false,
                    succeeded = false,
                    reason = "前置退路已承接，后续未尝试。",
                )
                return@forEachIndexed
            }

            if (availability[route] == true) {
                chosen = route
                chained = true
                traces += DegradeStepTrace(
                    stepIndex = index,
                    route = route,
                    attempted = true,
                    succeeded = true,
                    reason = "退路承接成功：${route.label}。",
                )
            } else {
                traces += DegradeStepTrace(
                    stepIndex = index,
                    route = route,
                    attempted = true,
                    succeeded = false,
                    reason = "退路不可用：${route.label}。",
                )
            }
        }

        val succeeded = chosen != null
        return DegradeOutcome(
            primary = chain.primary,
            succeeded = succeeded,
            chosenRoute = chosen,
            traces = traces,
            fallbackNote = if (succeeded) "" else fallbackNote.trim().ifBlank { DEFAULT_FALLBACK },
            atMs = nowMs,
        )
    }
}
