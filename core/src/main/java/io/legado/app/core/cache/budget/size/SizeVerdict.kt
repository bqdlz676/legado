package io.legado.app.core.cache.budget.size

/**
 * 容量预算分配的封闭结论：已分配 / 拒绝受理。两态互斥，禁 `null`、禁静默降级。
 *
 * 为什么不用抛异常：纯计算件在 core 层不应依赖平台异常体系；非法输入走 sealed 分支由
 * 接线层回源展示原因，测试可逐分支断言。
 */
sealed interface SizeVerdict {

    /** 正常结论：份额行齐备，[totalBytes] 严格等于传入的字节上限。 */
    data class Allocated(
        val rows: List<SizeRow>,
        val totalBytes: Long,
    ) : SizeVerdict

    /** 不可受理：输入非法（空类别 / 权重非正 / 下限为负 / 下限总和超上限等），本态不推演。 */
    data class Rejected(val reason: String) : SizeVerdict
}
