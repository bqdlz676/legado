package io.legado.app.core.host.cloudstep

/**
 * 云纹压印·涡卷测算主机。
 *
 * 由涡卷半径与线宽，测算涡圈数，判断是否糊涡并给出建议线宽。
 *
 * 排版约定：
 * 1. 糊涡判据：线宽 > 半径 / 3；整数除法先判零，线宽为零不参与除圈。
 * 2. 涡圈数 = 半径 / (线宽 × 2)，每圈在径向上往复占两个线宽。
 * 3. 负数先于空态拦截；半径为零、线宽为零归入空态。
 * 4. 纯 JVM，无平台依赖与协程；时间由 nowMs 入参携带，不读系统时钟。
 */
class CloudStepHost {

    /** 依据模型输入测算涡卷排布，返回四态之一。 */
    fun resolve(model: CloudStepModel): CloudStepState {
        if (model.radius < 0) {
            return CloudStepState.Failed(
                "涡卷半径不能为负：radius=${model.radius}"
            )
        }
        if (model.lineWidth < 0) {
            return CloudStepState.Failed(
                "线宽不能为负：lineWidth=${model.lineWidth}"
            )
        }

        val radius = model.radius
        val lineWidth = model.lineWidth
        if (radius == 0) {
            return CloudStepState.Empty(
                "半径为零，涡卷无圆心：radius=0"
            )
        }
        if (lineWidth == 0) {
            return CloudStepState.Empty(
                "线宽为零，涡卷无笔画：lineWidth=0"
            )
        }

        val ringCount = radius / (lineWidth * 2)
        val thirdRadius = radius / 3
        val blurry = lineWidth > thirdRadius
        val suggestedLineWidth = if (blurry) {
            thirdRadius.coerceAtLeast(1)
        } else {
            lineWidth
        }

        val stats = CloudStepStats(
            ringCount = ringCount,
            blurry = blurry,
            suggestedLineWidth = suggestedLineWidth
        )

        if (blurry) {
            return CloudStepState.Degraded(
                stats,
                "线宽 $lineWidth 逾半径之三分之一 $thirdRadius，涡圈糊连，建议收窄至 $suggestedLineWidth"
            )
        }
        return CloudStepState.Ready(stats)
    }
}
