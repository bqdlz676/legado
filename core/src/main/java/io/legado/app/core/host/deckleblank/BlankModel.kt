package io.legado.app.core.host.deckleblank

/**
 * 空态类型：深度为零、页高非法、粗糙度为零，以及参数齐备的常态。
 */
enum class BlankKind {
    DEPTH_ZERO,
    PAGE_HEIGHT_ILLEGAL,
    ROUGHNESS_ZERO,
    NORMAL
}

/**
 * 空态结果四态：Ready 常态；Degraded 留作降级文案；Empty 三类空态携带文案键；Failed 非法输入。
 */
sealed class BlankState {

    data class Ready(val profile: BlankProfile) : BlankState()

    data class Degraded(val profile: BlankProfile, val reason: String) : BlankState()

    data class Empty(val profile: BlankProfile) : BlankState()

    data class Failed(val reason: String) : BlankState()
}

/**
 * 文案键与建议语；profile 同时承载空态归属，便于上层按 kind 取文案。
 */
data class BlankProfile(
    val kind: BlankKind,
    val copyKey: String,
    val suggestion: String,
    val atMs: Long
)
