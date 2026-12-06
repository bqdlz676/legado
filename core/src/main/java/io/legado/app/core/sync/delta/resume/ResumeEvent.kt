package io.legado.app.core.sync.delta.resume

/**
 * 续传状态机事件；与 [ResumeState] 共同构成合法转移表。
 * 为什么事件也枚举化：合法转移表要按 (状态, 事件) 二元组穷举匹配，自由字符串事件无法在
 * 编译期兜底，拼错的事件名会被静默当成非法转移。
 */
enum class ResumeEvent {
    /** 开始新会话：IDLE → PARTIAL，偏移归零。 */
    Start,

    /** 收到一个分片：PARTIAL 内推进偏移；携带字节数由入参 bytes 提供。 */
    ChunkReceived,

    /** 全部分片收齐：PARTIAL → DONE。 */
    Complete,

    /** 传输失败：PARTIAL → FAILED，保留当前偏移作断点。 */
    Fail,

    /** 失败后重试：FAILED → PARTIAL，从上次断点偏移继续。 */
    Retry,

    /** 复位：DONE / FAILED → IDLE，偏移归零。 */
    Reset,
}
