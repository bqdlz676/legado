package io.legado.app.core.host.progressrepair.detect

/**
 * 异常判定阈值（纯 JVM 值对象）。
 *
 * 阈值可配；负数经 [of] 工厂钳到 0——阈值语义是"至少达到多少才记异常"，
 * 负数会反向放宽判定，无意义，统一兜到 0。边界比较一律含等号（≥ 命中）。
 *
 * @property regressChapterLag 章序回退几章以内视为小幅回退（交修复层折中，超过则保旧）。
 * @property regressOffsetLag 同章下标滞后多少记倒退；退步差 ≥ 该值即命中（含等号）。
 * @property stallWindowMs 停滞窗口毫秒；两快照间隔 ≥ 该窗口且位置不变即停滞（含等号）。
 */
data class AnomalyThreshold(
    val regressChapterLag: Int,
    val regressOffsetLag: Int,
    val stallWindowMs: Long,
) {
    companion object {
        /** 出厂默认：章序容差 1 章、下标容差 5 字、停滞窗口 30 分钟。 */
        val DEFAULT = AnomalyThreshold(regressChapterLag = 1, regressOffsetLag = 5, stallWindowMs = 30L * 60L * 1000L)

        /** 配装入参工厂；三个阈值为负数时钳到 0，避免反向放宽判定。 */
        fun of(regressChapterLag: Int, regressOffsetLag: Int, stallWindowMs: Long): AnomalyThreshold =
            AnomalyThreshold(
                regressChapterLag = if (regressChapterLag < 0) 0 else regressChapterLag,
                regressOffsetLag = if (regressOffsetLag < 0) 0 else regressOffsetLag,
                stallWindowMs = if (stallWindowMs < 0L) 0L else stallWindowMs,
            )
    }
}
