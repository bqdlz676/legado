package io.legado.app.ui.timeline.port

/**
 * FU-703 播放三态端口（乙组 W8 · 战役播报接缝）。
 *
 * 规格：`docs/规格/乙-宿主界面-详细-20261205.md` §FU-703。
 *
 * 口径：
 * - [acquire] 抢占播报声道；声道已被占用时返回 false。
 * - [release] 释放声道；必须幂等：未占用时重复调用不得抛穿透。
 * - 显式选择的模式不得被系统音量变化覆盖；系统音量事件只允许做快照记录，
 *   不得回写翻转已选模式。
 *
 * 边界：端口不直调 SoundPool / AudioManager，不持播放队列；真实播放实现由
 * 装配层注入，本包不造播报数据。
 */

/** 喇叭播放三态。 */
enum class SpkMode {
    /** 显式开启播报。 */
    ON,

    /** 显式静音。 */
    MUTED,

    /** 跟随系统音量。 */
    FOLLOW_SYSTEM,
}

/** 播报声道占用与模式查询端口。 */
interface SpeakerPlaybackPort {
    /**
     * 抢占播报声道。
     *
     * @return 抢占成功 true；声道已被其他方占用 false。
     */
    fun acquire(): Boolean

    /** 释放声道；幂等：重复调用、未占用调用均安全，不得抛穿透。 */
    fun release()

    /** 当前播放模式；显式选择不随后台系统音量变化被覆盖。 */
    fun currentMode(): SpkMode
}
