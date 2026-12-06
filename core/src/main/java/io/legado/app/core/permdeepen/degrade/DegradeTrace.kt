package io.legado.app.core.permdeepen.degrade

/**
 * 单步降级留痕：链条上每一条退路都落一条记录，成功 / 不可用 / 未尝试三种口径分开记。
 *
 * 为什么每步都留痕而不是只记最终结果：降级链可能跨多步退让，出问题时要能回源
 * 「哪一步不可用、哪一步承接、后面几步为何没走到」，留痕只读、不参与再次裁决。
 */
data class DegradeStepTrace(
    /** 在链条中的下标（从 0 起），与 [DegradeChain.routes] 下标对齐。 */
    val stepIndex: Int,
    /** 本步退路。 */
    val route: DegradeRoute,
    /** 是否进入过本步裁决：被前置承接跳过、没走到的步长为 `false`。 */
    val attempted: Boolean,
    /** 尝试后是否承接成功；未尝试恒为 `false`。 */
    val succeeded: Boolean,
    /** 一句留痕说明：口径固定，供报告展示回源，恒非空。 */
    val reason: String,
)

/**
 * 一轮降级裁决的只读回执：承接结论、选中退路、全链留痕、兜底说明与时刻戳。
 *
 * 为什么兜底说明与留痕分离：说明是展示层原料，留痕是计算过程；全链失败时说明收口到
 * [fallbackNote]，承接成功时它为空串，调用方不得把空串当错误文案展示。
 */
data class DegradeOutcome(
    /** 主能力标识，回写自链条规格。 */
    val primary: String,
    /** 是否有任一条退路承接成功。 */
    val succeeded: Boolean,
    /** 承接成功的退路；全链失败为 `null`。 */
    val chosenRoute: DegradeRoute?,
    /** 链条全步留痕；空链条时留痕为空表。 */
    val traces: List<DegradeStepTrace>,
    /** 全链失败时的最终兜底说明；成功时为空串。 */
    val fallbackNote: String,
    /** 裁决时刻戳：调用方注入的墙钟毫秒值，本包不读系统时钟。 */
    val atMs: Long,
)
