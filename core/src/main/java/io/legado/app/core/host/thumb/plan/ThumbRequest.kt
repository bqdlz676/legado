package io.legado.app.core.host.thumb.plan

import io.legado.app.core.host.thumb.size.ThumbSpec

/**
 * 缩略图请求优先级：可视区立即要，预取窗口提前备。
 * 为什么分两级：可视区阻塞渲染，必须排在最前；预取让路给新滑入的可视区。
 */
enum class RequestPriority {
    /** 可视区内：当前屏幕正在展示，优先解码。 */
    VISIBLE,

    /** 预取窗口：附近几册，闲时再备。 */
    PREFETCH,
}

/**
 * 单条缩略图请求（不可变）：书 id + 目标规格 + 优先级。
 *
 * @property bookId 书稳定标识；空白拒收。
 * @property spec 目标宽高与质量档。
 * @property priority 见 [RequestPriority]。
 */
data class ThumbRequest(
    val bookId: String,
    val spec: ThumbSpec,
    val priority: RequestPriority,
) {
    init {
        require(bookId.isNotBlank()) { "bookId must not be blank" }
    }

    /**
     * 去重判据：同一本书同一规格视为同一条请求。
     * 优先级不在键里：由 [ThumbPlanner] 合并同键请求时取更急的一档（预取先到、可视后到时升级为可视）。
     */
    fun dedupKey(): String = "${bookId}|${spec.width}x${spec.height}|${spec.quality.name}"
}
