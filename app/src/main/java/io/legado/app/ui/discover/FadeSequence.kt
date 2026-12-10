package io.legado.app.ui.discover

/**
 * FU-251 占位与淡入时序（乙-6 发现页与导航，挂载 D21）。
 *
 * 〔纯函数〕[fadePlan] 不读时钟、不读全局状态、不调平台 API，同输入两次调用逐元素相等，
 * 可直接单测。
 *
 * 〔口径〕
 *  - 第 i 项（0 起）基准延迟 = `baseDelayMs × (i + 1)`，错峰递增；
 *  - 总时长受 [capMs] 钳制：任一项延迟不得超过 cap，禁无限延迟；
 *  - `count <= 0` 返回空表；`baseDelayMs < 0` 按 0 兜底；`capMs <= 0` 全表钳为 0；
 *  - 返回表长度恒等于合法 count，元素非负、单调不递减。
 */
object FadeSequence {

    /** 默认错峰基数（毫秒）。 */
    const val DEFAULT_BASE_DELAY_MS: Long = 40L

    /** 默认总时长上限（毫秒）。 */
    const val DEFAULT_CAP_MS: Long = 400L

    /**
     * 生成 `count` 张卡的错峰淡入延迟表。
     *
     * @param count 卡数；<= 0 返回空表。
     * @param baseDelayMs 第 1 项基准延迟（毫秒）；负数按 0。
     * @param capMs 总时长上限（毫秒）；任一项延迟钳制到该值；<= 0 全表为 0。
     * @return 与 count 等长的延迟表（毫秒），非负、单调不递减、每项 ≤ capMs。
     */
    fun fadePlan(
        count: Int,
        baseDelayMs: Long = DEFAULT_BASE_DELAY_MS,
        capMs: Long = DEFAULT_CAP_MS,
    ): List<Long> {
        if (count <= 0) return emptyList()
        val base = baseDelayMs.coerceAtLeast(0L)
        val cap = if (capMs > 0L) capMs else 0L
        return List(count) { index ->
            (base * (index + 1L)).coerceAtMost(cap)
        }
    }
}
