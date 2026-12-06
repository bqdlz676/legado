package io.legado.app.core.audio.ttsplan.queue

/**
 * 播放队列循环模式（纯 JVM 枚举件）。
 *
 * 为什么存在：切下一项的口径随模式变——顺序播完即止、单曲重复、列表循环；模式集中
 * 枚举，队列主体按同一表分支，避免散落字符串判断。
 */
enum class QueueMode(val displayName: String) {
    /** 顺序播放：播到队尾停止，不回绕。 */
    SEQUENTIAL("顺序播放"),

    /** 单曲循环：当前项播完重复自身，不推进队列。 */
    SINGLE_LOOP("单曲循环"),

    /** 列表循环：播到队尾回到队首。 */
    LIST_LOOP("列表循环"),
}
