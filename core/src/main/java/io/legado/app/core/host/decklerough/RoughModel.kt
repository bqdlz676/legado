package io.legado.app.core.host.decklerough

/**
 * 纸面粗糙度（0–1000）与纸厚结果四态：
 * Ready 可用；Degraded 过粗或过厚降级；Empty 粗糙度为零；Failed 输入非法。
 */
sealed class RoughState {

    data class Ready(val profile: RoughProfile) : RoughState()

    data class Degraded(val profile: RoughProfile, val reason: String) : RoughState()

    object Empty : RoughState()

    data class Failed(val reason: String) : RoughState()
}

/**
 * 起毛条数、是否露纤维与建议手感值。全部整数，nowMs 由入参传入。
 */
data class RoughProfile(
    val roughness: Int,
    val thickness: Int,
    val fuzzThreads: Int,
    val fiberExposed: Boolean,
    val handfeel: Int,
    val atMs: Long
)
