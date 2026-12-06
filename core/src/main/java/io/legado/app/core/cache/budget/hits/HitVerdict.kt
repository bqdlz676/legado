package io.legado.app.core.cache.budget.hits

/**
 * 命中记录的封闭结论：已记录 / 拒绝受理。两态互斥，禁 `null`、禁静默降级。
 *
 * 为什么不用抛异常：纯计算件在 core 层不依赖平台异常体系；非法输入走 sealed 分支，
 * 测试可逐分支断言。
 */
sealed interface HitVerdict {

    /** 正常结论：计数已累加，分桶已按 nowMs 对齐与剪除，携带新快照。 */
    data class Recorded(val snapshot: HitSnapshot) : HitVerdict

    /** 不可受理：输入非法（窗口 / 桶长非正、桶长超窗口、nowMs 为负、计数为负等）。 */
    data class Rejected(val reason: String) : HitVerdict
}
