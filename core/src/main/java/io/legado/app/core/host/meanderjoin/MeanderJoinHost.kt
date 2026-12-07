package io.legado.app.core.host.meanderjoin

/**
 * 回纹边饰·接头主机。
 *
 * 由转角数与非转角段数，给出接头数、是否需转角件与总段数。
 *
 * 排版约定：
 * 1. 总段数 = 转角数 + 直段数；闭环边框接头数与总段数相等。
 * 2. 转角数 > 0 即需配转角件；段数为零按空态，不作除法。
 * 3. 负数先于空态拦截，求和用 Int 中间量。
 * 4. 纯 JVM，无平台依赖与协程。
 */
class MeanderJoinHost {

    /** 依据模型输入测算接头，返回四态之一。 */
    fun resolve(model: MeanderJoinModel): MeanderJoinState {
        if (model.cornerCount < 0) {
            return MeanderJoinState.Failed(
                "转角数不能为负：cornerCount=${model.cornerCount}"
            )
        }
        if (model.straightCount < 0) {
            return MeanderJoinState.Failed(
                "直段数不能为负：straightCount=${model.straightCount}"
            )
        }

        val totalSegments = model.cornerCount + model.straightCount
        if (totalSegments == 0) {
            return MeanderJoinState.Empty(
                "转角数与直段数同时为零，无边饰可接"
            )
        }

        val needsCornerPiece = model.cornerCount > 0
        val stats = MeanderJoinStats(
            jointCount = totalSegments,
            needsCornerPiece = needsCornerPiece,
            totalSegments = totalSegments
        )

        if (model.cornerCount == 0) {
            return MeanderJoinState.Degraded(
                stats,
                "仅有 $totalSegments 段直段、无转角，不配转角件"
            )
        }
        if (model.straightCount == 0) {
            return MeanderJoinState.Degraded(
                stats,
                "仅有 $totalSegments 处转角、缺直段衔接"
            )
        }
        return MeanderJoinState.Ready(stats)
    }
}
