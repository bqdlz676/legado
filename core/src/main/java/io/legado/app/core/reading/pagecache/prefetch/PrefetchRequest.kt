package io.legado.app.core.reading.pagecache.prefetch

import io.legado.app.core.reading.pagecache.key.PageKey

/** 翻页方向：正向（往后读，页序递增）/ 反向（往前读，页序递减）。 */
enum class PrefetchDirection {
    FORWARD,
    BACKWARD,
}

/** 预取优先级：高为紧邻本次阅读方向的一侧，普通为另一侧邻页。 */
enum class PrefetchPriority {
    HIGH,
    NORMAL,
}

/**
 * 预取请求：页键 [key] + 方向 [direction] + 优先级 [priority]；不可变纯数据。
 * 非法页键不出请求（[of] 返 null），不抛异常。
 */
data class PrefetchRequest(
    val key: PageKey,
    val direction: PrefetchDirection,
    val priority: PrefetchPriority,
) {
    companion object {
        /** 组装；键非法返 null。 */
        fun of(
            key: PageKey,
            direction: PrefetchDirection,
            priority: PrefetchPriority,
        ): PrefetchRequest? =
            if (!key.valid) null else PrefetchRequest(key, direction, priority)
    }
}
