package io.legado.app.core.host.decklewash

/**
 * 水洗次数与色差结果四态：
 * Ready 余量充足；Degraded 接近停洗阈值；Empty 未洗且无色差；Failed 输入非法。
 */
sealed class WashState {

    data class Ready(val profile: WashProfile) : WashState()

    data class Degraded(val profile: WashProfile, val reason: String) : WashState()

    object Empty : WashState()

    data class Failed(val reason: String) : WashState()
}

/**
 * 累计色差钳制在 0–1000；needStop 为超过 840 的停洗标记；suggestedCount 为还可洗次数。
 */
data class WashProfile(
    val washCount: Int,
    val colorDiff: Int,
    val cumulativeDiff: Int,
    val needStop: Boolean,
    val suggestedCount: Int,
    val atMs: Long
)
