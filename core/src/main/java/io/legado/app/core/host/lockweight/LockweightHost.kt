package io.legado.app.core.host.lockweight

/**
 * 回字锁纹·压深主机。
 *
 * 由压深与纸厚测算凸高、压穿与否、建议压深与安全余量。
 *
 * 排版约定：
 * 1. 压穿判据：pressDepth > paperThickness * 3 / 5；纸厚为零先归空态，不参与除法。
 * 2. 凸高 = 纸厚 - 压深，低于零时夹到零；建议压深 = 纸厚 * 3 / 5。
 * 3. 负数先于空态拦截；压深为零、纸厚为零归入空态。
 * 4. 纯 JVM，无平台依赖与协程；时间由 nowMs 入参携带，不读系统时钟。
 */
class LockweightHost {

    /** 依据模型输入测算压深方案，返回四态之一。 */
    fun resolve(model: LockweightModel): LockweightState {
        if (model.pressDepth < 0) {
            return LockweightState.Failed("压深不能为负：pressDepth=${model.pressDepth}")
        }
        if (model.paperThickness < 0) {
            return LockweightState.Failed("纸厚不能为负：paperThickness=${model.paperThickness}")
        }
        if (model.paperThickness == 0) {
            return LockweightState.Empty("纸厚为零，压深无参照：paperThickness=0")
        }
        if (model.pressDepth == 0) {
            return LockweightState.Empty("压深为零，锁纹未入纸：pressDepth=0")
        }

        val pressDepth = model.pressDepth
        val paperThickness = model.paperThickness
        val suggestedDepth = paperThickness.toLong() * 3 / 5
        val punchedThrough = pressDepth > suggestedDepth
        val convexHeight = (paperThickness - pressDepth).coerceAtLeast(0)
        val safeMargin = suggestedDepth - pressDepth

        val stats = LockweightStats(
            convexHeight = convexHeight,
            punchedThrough = punchedThrough,
            suggestedDepth = suggestedDepth.toInt(),
            safeMargin = safeMargin.toInt()
        )

        if (punchedThrough) {
            return LockweightState.Degraded(
                stats,
                "压深 $pressDepth 逾纸厚五分之三 $suggestedDepth，已压穿，建议回落至 $suggestedDepth"
            )
        }
        return LockweightState.Ready(stats)
    }
}
