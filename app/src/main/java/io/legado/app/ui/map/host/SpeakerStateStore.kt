package io.legado.app.ui.map.host

/**
 * FU-704 喇叭三态持久化（乙-7 人物与沙盘，挂载沙盘页 / 设置页）。
 *
 * 〔三态〕[SpeakerMode.ON] 开 / [SpeakerMode.MUTED] 静音 / [SpeakerMode.FOLLOW_SYSTEM] 跟随系统。
 * 〔持久化〕选择经 [SpeakerSettingsPort] 落设置，重启后由新实例回读保持；
 * 〔显式优先〕用户显式选择后，系统音量变化**不得覆盖**该选择；
 * 仅未做过显式选择、且处于跟随系统态时，才采纳系统音量。
 *
 * 〔依赖〕规格要求依赖 FU-703 音频播放端口；工作树核查：FU-703 尚无抽象播放端口
 * （现直调 `InkSoundPool` / SoundPool，丙-5 端口规格标「需补接缝」），故播放侧留只读
 * 适配壳 [SpeakerPlaybackAdapter]，默认 [MissingSpeakerPlaybackAdapter] 标依赖缺失；
 * 本存储件不直连 SoundPool、不造播放数据。
 *
 * 〔边界〕Host 不持 View、不 startActivity；持久化与平台音量回调归装配层。
 */

/** 喇叭三态封闭集。 */
enum class SpeakerMode {
    /** 开：有声。 */
    ON,

    /** 静音：无声。 */
    MUTED,

    /** 跟随系统：随系统音量口径走。 */
    FOLLOW_SYSTEM,
}

/**
 * 设置持久化端口：Host 不直触 `SharedPreferences`；生产接设置存储，测试用内存替身。
 */
interface SpeakerSettingsPort {

    /** 读取上次留存模式键；无留存返回 null。 */
    fun readMode(): String?

    /** 写入模式键。 */
    fun writeMode(mode: SpeakerMode)
}

/**
 * FU-703 播放端口适配壳（依赖缺失）。
 *
 * 〔依赖缺失〕FU-703 音频播放端口未交付；本口只声明应用音量的适配面，
 * 默认壳无副作用，待播放端口落地后由装配层替换。
 */
interface SpeakerPlaybackAdapter {

    /** 真实播放端口是否已接入；缺失期恒 false。 */
    val available: Boolean

    /** 按当前模式与系统音量应用播放音量；缺失期 no-op。 */
    fun applyVolume(mode: SpeakerMode, systemVolume: Float)
}

/** 缺失期默认壳：只读、无副作用。 */
object MissingSpeakerPlaybackAdapter : SpeakerPlaybackAdapter {
    override val available: Boolean = false

    override fun applyVolume(mode: SpeakerMode, systemVolume: Float) = Unit
}

/**
 * 喇叭状态不可变快照。
 *
 * @param mode 当前三态。
 * @param explicit 用户是否做过显式选择；显式选择不被系统音量变化覆盖。
 * @param systemVolume 最近一次系统音量（0~1）；未读到为 null。
 * @param persisted 当前模式是否已写入持久化端口。
 */
data class SpeakerState(
    val mode: SpeakerMode,
    val explicit: Boolean,
    val systemVolume: Float?,
    val persisted: Boolean,
)

/**
 * 喇叭三态存储件。
 *
 * 纪律：状态收口在本类；不持 View、不 startActivity；播放应用经
 * [SpeakerPlaybackAdapter] 口，持久化经 [SpeakerSettingsPort] 口。
 */
class SpeakerStateStore(
    private val settings: SpeakerSettingsPort? = null,
    private val playback: SpeakerPlaybackAdapter = MissingSpeakerPlaybackAdapter,
) {
    private var mode: SpeakerMode = SpeakerMode.FOLLOW_SYSTEM
    private var explicit: Boolean = false
    private var systemVolume: Float? = null
    private var persisted: Boolean = false

    init {
        // 重启保持：构造即回读上次留存；非法键回退跟随系统，不抛穿透。
        settings?.readMode()?.let { raw ->
            runCatching { SpeakerMode.valueOf(raw) }.getOrNull()?.let { mode = it }
        }
        persisted = settings != null
    }

    /** 当前不可变快照。 */
    fun current(): SpeakerState = SpeakerState(
        mode = mode,
        explicit = explicit,
        systemVolume = systemVolume,
        persisted = persisted,
    )

    /** 当前模式。 */
    fun mode(): SpeakerMode = mode

    /** 是否显式选择过。 */
    fun isExplicit(): Boolean = explicit

    /**
     * 用户显式选择模式：登记显式标记并写持久化；此后系统音量变化不覆盖本选择。
     */
    fun select(mode: SpeakerMode) {
        this.mode = mode
        this.explicit = true
        settings?.writeMode(mode)
        playback.applyVolume(mode, systemVolume ?: DEFAULT_SYSTEM_VOLUME)
    }

    /**
     * 系统音量变化回调。
     * 口径：只记录系统音量快照；显式选择已生效时**不改动**已选模式。
     * 未显式选择且处于跟随系统态时，模式仍保持 [SpeakerMode.FOLLOW_SYSTEM]，
     * 由后续播放侧按系统音量取态。
     */
    fun onSystemVolumeChanged(volume: Float) {
        systemVolume = volume.coerceIn(0f, 1f)
        // 显式优先：显式选择不被系统音量变化翻转；此处不写 mode、不写持久化。
    }

    /** 播放端口是否已接真实实现（缺失期 false）。 */
    fun playbackAvailable(): Boolean = playback.available

    /** 三态落点：无显式选择的初始 / 空态。 */
    fun isEmpty(): Boolean = !explicit && systemVolume == null

    /** 三态落点：外部变更等待应用（进入后台 / 切换后回填期间）。 */
    fun isLoading(): Boolean = enteredApplying

    /** 三态落点：端口异常等失败态；本存储件不吞异常，失败经回读 error 暴露。 */
    fun isFailed(): Boolean = lastError != null

    /** 最近失败原因。 */
    fun currentError(): String? = lastError

    private var enteredApplying: Boolean = false
    private var lastError: String? = null

    /** 装配层通知：开始应用音量（加载态落点）。 */
    fun markApplying() {
        enteredApplying = true
    }

    /** 装配层通知：音量应用完成。 */
    fun markApplied() {
        enteredApplying = false
        lastError = null
    }

    /** 装配层登记应用失败原因（失败态落点）。 */
    fun markApplyFailed(message: String) {
        enteredApplying = false
        lastError = message
    }

    private companion object {
        /** 无系统音量快照时的兜底音量（中性值，不代表真实系统音量）。 */
        const val DEFAULT_SYSTEM_VOLUME: Float = 0.5f
    }
}
