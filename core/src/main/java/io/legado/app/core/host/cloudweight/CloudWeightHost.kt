package io.legado.app.core.host.cloudweight

/**
 * 云纹压印·压深测算主机。
 *
 * 由压深与纸厚，测算凸起高，判断是否压透并给出建议压深。
 *
 * 排版约定：
 * 1. 压透判据：压深 > 纸厚 × 2 / 3；整数除法先判零，纸厚为零不参与除算。
 * 2. 凸起高 = 压深 / 2，压入多少、背面隆起几何之半。
 * 3. 负数先于空态拦截；纸厚为零归入空态。
 * 4. 纯 JVM，无平台依赖与协程；时间由 nowMs 入参携带，不读系统时钟。
 */
class CloudWeightHost {

    /** 依据模型输入测算压深，返回四态之一。 */
    fun resolve(model: CloudWeightModel): CloudWeightState {
        if (model.depth < 0) {
            return CloudWeightState.Failed(
                "压深不能为负：depth=${model.depth}"
            )
        }
        if (model.paperThickness < 0) {
            return CloudWeightState.Failed(
                "纸厚不能为负：paperThickness=${model.paperThickness}"
            )
        }

        val depth = model.depth
        val paperThickness = model.paperThickness
        if (paperThickness == 0) {
            return CloudWeightState.Empty(
                "纸厚为零，压深参照系无法成立：paperThickness=0"
            )
        }

        val raisedHeight = depth / 2
        val safeDepth = paperThickness * 2 / 3
        val pressedThrough = depth > safeDepth
        val suggestedDepth = if (pressedThrough) safeDepth else depth

        val stats = CloudWeightStats(
            raisedHeight = raisedHeight,
            pressedThrough = pressedThrough,
            suggestedDepth = suggestedDepth
        )

        if (pressedThrough) {
            return CloudWeightState.Degraded(
                stats,
                "压深 $depth 逾纸厚三分之二 $safeDepth，纸面压透，建议减浅至 $suggestedDepth"
            )
        }
        return CloudWeightState.Ready(stats)
    }
}
