package io.legado.app.core.host.decklerough

/**
 * 由粗糙度与纸厚推算起毛条数、露纤维标记与建议手感值。
 * 纯 JVM 整数运算；粗糙度合法区间 0–1000，除法前先判零。
 */
class RoughHost {

    fun evaluate(roughness: Int, thickness: Int, nowMs: Long): RoughState {
        if (thickness <= 0) {
            return RoughState.Failed("thickness<=0")
        }
        if (roughness < 0 || roughness > 1000) {
            return RoughState.Failed("roughness out of range")
        }
        if (roughness == 0) {
            return RoughState.Empty
        }

        val fuzzThreads = roughness / 10 + thickness / 2
        val fiberExposed = roughness > 700
        val handfeel = 1000 - roughness
        val profile = RoughProfile(
            roughness = roughness,
            thickness = thickness,
            fuzzThreads = fuzzThreads,
            fiberExposed = fiberExposed,
            handfeel = handfeel,
            atMs = nowMs
        )

        return when {
            roughness > 900 -> RoughState.Degraded(profile, "roughness>900")
            thickness > 200 -> RoughState.Degraded(profile, "thickness>200")
            else -> RoughState.Ready(profile)
        }
    }

    fun exposedThreshold(): Int = 700

    fun degradedThreshold(): Int = 900
}
