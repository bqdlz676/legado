package io.legado.app.core.host.lockloop

/**
 * 回字锁纹·环框主机。
 *
 * 由外框边长与内框边长测算单道环宽、奇偶余数、内框过小与否与可排道数。
 *
 * 排版约定：
 * 1. 过小判据：inner < outer / 3；外框为零先归空态，不参与除法。
 * 2. 环宽 = (outer - inner) / 2；余数 = 外内差 - 2 * 环宽，只取 0 或 1。
 * 3. 负数先于空态拦截；内框大于外框归入失败。
 * 4. 纯 JVM，无平台依赖与协程；时间由 nowMs 入参携带，不读系统时钟。
 */
class LockloopHost {

    /** 依据模型输入测算回字环框，返回四态之一。 */
    fun resolve(model: LockloopModel): LockloopState {
        if (model.outer < 0) {
            return LockloopState.Failed("外框边长不能为负：outer=${model.outer}")
        }
        if (model.inner < 0) {
            return LockloopState.Failed("内框边长不能为负：inner=${model.inner}")
        }
        if (model.outer == 0) {
            return LockloopState.Empty("外框为零，回字环框无可围：outer=0")
        }
        if (model.inner == 0) {
            return LockloopState.Empty("内框为零，环心留空不足：inner=0")
        }
        if (model.inner > model.outer) {
            return LockloopState.Failed(
                "内框不能大于外框：inner=${model.inner} > outer=${model.outer}"
            )
        }

        val outer = model.outer
        val inner = model.inner
        val gap = outer - inner
        val ringWidth = gap / 2
        val residual = gap - 2 * ringWidth
        val third = outer / 3
        val tooSmall = inner < third
        val layers = if (ringWidth > 0) outer / ringWidth else 0

        val stats = LockloopStats(
            ringWidth = ringWidth,
            residual = residual,
            tooSmall = tooSmall,
            layers = layers
        )

        if (tooSmall) {
            return LockloopState.Degraded(
                stats,
                "内框 $inner 小于外框三分之一 $third，环心过窄，建议放宽内框"
            )
        }
        return LockloopState.Ready(stats)
    }
}
