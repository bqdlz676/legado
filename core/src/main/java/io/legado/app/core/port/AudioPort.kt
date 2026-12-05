package io.legado.app.core.port

/**
 * 音频播放端口（FU-703：曲目播放 / 停止 / 状态查询）。
 *
 * 为什么需要它：阅读伴听 / 音效需要按曲目控制播放通道；功能器官若直调平台播放器实例，
 * 纯 JVM 单测就要起播放环境才能断言启停顺序与音量 / 倍率口径。本端口把「按曲目 id 控制
 * 播放」抽象出去：生产实现桥到仓内既有播放件，测试实现落内存状态表。
 *
 * 分工冻结（与仓内既有音频端口并存，R5 对照组，互不吞并）：
 *  - `TtsPort` 管文本语音合成（入队 / 暂停 / 恢复 / 进度回调）；
 *  - `AudioFocusPort` 管音频焦点申请 / 释放与抢占事件；
 *  - 本端口只管曲目播放控制：起播 / 停止 / 状态查询。焦点仲裁归 `AudioFocusPort`，
 *    合成朗读归 `TtsPort`；本端口只 [PlayState] 观测被压低（ducking）后的状态，
 *    不申请、不释放焦点。
 *
 * 参数顺序与单位（接缝类最常见缺陷，钉死在契约里）：
 *  - [play] 入参顺序固定为 `id, vol, speed`；
 *  - `vol` 音量取 `0f..1f` 线性区间（`0f` 静音、`1f` 满音量），**不是** `0..100` 百分制；
 *  - `speed` 为播放倍率（`1f` = 原速），不是百分比、不是毫秒偏移；
 *  - `id` 为曲目稳定标识，不带平台句柄。
 *
 * 零平台包依赖（不引用 android / androidx / ui 包）。
 */
interface AudioPort {

    /**
     * 起播指定曲目；重复调用按覆盖语义切换到该曲目。
     *
     * @param id 曲目稳定标识。
     * @param vol 音量，闭区间 `0f..1f`；越界值由实现收敛到区间内。
     * @param speed 播放倍率，`1f` 为原速；越界值由实现按既有档位收敛。
     */
    fun play(id: String, vol: Float, speed: Float)

    /** 停止指定曲目；未在播放的 id 调用不抛异常。 */
    fun stop(id: String)

    /** 查询指定曲目当前状态；未知 id 返回 [PlayState.IDLE]。 */
    fun state(id: String): PlayState
}

/**
 * 播放三态；由本端口定义，实现 / 测试共用同一套枚举。
 */
enum class PlayState {
    /** 未在播放（含未知 id、已停止、初始态）。 */
    IDLE,

    /** 正在播放。 */
    PLAYING,

    /** 被短暂压低音量（ducking）：焦点被短暂抢占、让出通道后的观测态；焦点仲裁本身不归本端口。 */
    DUCKING,
}
