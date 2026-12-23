package io.legado.app.core.host.cloudloop

/**
 * 云纹压印·云头排布主机。
 *
 * 由云头数与本宽，测算单云宽、间隙，判断是否需缩云并给出建议云宽。
 *
 * 排版约定：
 * 1. 缩云判据：单云宽 > 本宽 / 2；整数除法先判零，云头为零不参与除法。
 * 2. 单云宽 = 本宽 / 云头数；余数摊到云头之间的间隙上。
 * 3. 负数先于空态拦截；云头为零、本宽为零归入空态。
 * 4. 纯 JVM，无平台依赖与协程；时间由 nowMs 入参携带，不读系统时钟。
 */
class CloudLoopHost {

    /** 依据模型输入测算云头排布，返回四态之一。 */
    fun resolve(model: CloudLoopModel): CloudLoopState {
        if (model.headCount < 0) {
            return CloudLoopState.Failed(
                "云头数不能为负：headCount=${model.headCount}"
            )
        }
        if (model.boardWidth < 0) {
            return CloudLoopState.Failed(
                "本宽不能为负：boardWidth=${model.boardWidth}"
            )
        }

        val headCount = model.headCount
        val boardWidth = model.boardWidth
        if (headCount == 0) {
            return CloudLoopState.Empty(
                "云头为零，云纹无可排布：headCount=0"
            )
        }
        if (boardWidth == 0) {
            return CloudLoopState.Empty(
                "本宽为零，云纹参照系无法成立：boardWidth=0"
            )
        }

        val singleCloudWidth = boardWidth / headCount
        val remainder = boardWidth - headCount * singleCloudWidth
        val gap = if (headCount > 1) remainder / (headCount - 1) else 0
        val halfWidth = boardWidth / 2
        val needsShrink = singleCloudWidth > halfWidth
        val suggestedCloudWidth = if (needsShrink) {
            halfWidth.coerceAtLeast(1)
        } else {
            singleCloudWidth
        }

        val stats = CloudLoopStats(
            singleCloudWidth = singleCloudWidth,
            gap = gap,
            needsShrink = needsShrink,
            suggestedCloudWidth = suggestedCloudWidth
        )

        if (needsShrink) {
            return CloudLoopState.Degraded(
                stats,
                "单云宽 $singleCloudWidth 逾本宽之半 $halfWidth，云头过饱，建议缩云至 $suggestedCloudWidth"
            )
        }
        return CloudLoopState.Ready(stats)
    }
}
