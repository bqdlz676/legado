package io.legado.app.core.shelfpin.sync

// 增量操作：ADD 固定 / REMOVE 解除；atMs 为操作时间戳，回放按它升序，后到覆盖先到
data class PinDelta(
    val bookId: String,
    val op: Op,
    val atMs: Long
) {
    enum class Op { ADD, REMOVE }
}
