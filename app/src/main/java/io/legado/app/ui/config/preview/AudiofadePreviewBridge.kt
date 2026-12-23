package io.legado.app.ui.config.preview

import io.legado.app.core.host.audiofade.AudiofadeHost
import io.legado.app.core.host.audiofade.AudiofadeStats
import io.legado.app.core.host.audiofade.FadeEnvelope
import io.legado.app.core.host.audiofade.FadeEvent
import io.legado.app.core.host.audiofade.FadeMark
import io.legado.app.core.host.audiofade.FadeStage

/**
 * 音频淡入淡出包络预览桥（纯 JVM，无 Android / Compose 依赖）。
 *
 * 职责边界：
 *  - 只把面板录入的包络四段时间点与取样时刻翻译成 core `audiofade` 事件；
 *    淡入 0→1000、保持 1000、淡出 1000→0 与越界夹紧口径全部收口在 [AudiofadeHost]，本桥不复制增益公式。
 *  - 对照口径：app 既有播放链路按播放器默认 / 系统淡入淡出设置，没有「四段时间点包络 + 取样增益」这一层；
 *    本面板只展示 core 包络取样曲线与状态，不改写既有播放链路。
 */
class AudiofadePreviewBridge(
    private val host: AudiofadeHost = AudiofadeHost(),
) {

    /** 本桥留存最近一次定义的包络参数（只读上屏用；判定仍以 core 快照为准）。 */
    private var envelope: FadeEnvelope? = null

    /** 本桥留存的取样轨迹（时刻 → 增益），用于上屏包络形状；复位随包络一起清空。 */
    private val probeLog = mutableListOf<ProbeSample>()

    /** 定义包络四段时间点；非法顺序由 core 落 Failed，本桥不兜底。 */
    fun define(
        fadeInStartMs: Long,
        fadeInEndMs: Long,
        fadeOutStartMs: Long,
        fadeOutEndMs: Long,
    ) {
        envelope = FadeEnvelope(fadeInStartMs, fadeInEndMs, fadeOutStartMs, fadeOutEndMs)
        host.dispatch(FadeEvent.Define(fadeInStartMs, fadeInEndMs, fadeOutStartMs, fadeOutEndMs))
    }

    /** 按当前时刻取样一次；越界时刻的增益由 core 夹紧到 0。 */
    fun probe(nowMs: Long) {
        host.dispatch(FadeEvent.Probe(nowMs))
        probeLog.add(ProbeSample(nowMs, host.state.gain))
    }

    /** 复位：清空包络与取样轨迹（累计统计不清零）。 */
    fun reset() {
        envelope = null
        probeLog.clear()
        host.dispatch(FadeEvent.Reset)
    }

    /** 当前包络快照只读视图。 */
    fun snapshot(): AudiofadePreviewView {
        val state = host.state
        return AudiofadePreviewView(
            envelope = envelope,
            gain = state.gain,
            configured = state.configured,
            samples = probeLog.toList(),
            stage = host.stage,
            reason = host.reason,
            lastMark = host.lastMark,
            lastHint = host.lastHint,
            stats = host.stats,
        )
    }

    companion object {

        /** 面板样例包络：0ms 起淡入、1000ms 满增益、2000ms 起淡出、3000ms 归零。 */
        val SampleEnvelope: FadeEnvelope = FadeEnvelope(
            fadeInStartMs = 0L,
            fadeInEndMs = 1_000L,
            fadeOutStartMs = 2_000L,
            fadeOutEndMs = 3_000L,
        )

        /** 面板预设取样时刻（毫秒）：包络外 / 淡入段 / 保持段 / 淡出段 / 包络外。 */
        val SampleProbeTimes: List<Long> = listOf(-100L, 500L, 1_500L, 2_500L, 3_100L)
    }
}

/** 一次取样轨迹点（纯数据，时刻与增益均来自 core 快照）。 */
data class ProbeSample(val nowMs: Long, val gain: Int)

/**
 * 一帧包络对照视图（app 上屏模型，纯数据）。
 *
 * @property envelope 最近一次定义的包络；未定义为 null。
 * @property gain 最近一次取样增益，恒落在 [0, 1000]。
 * @property configured 包络是否已定义。
 * @property samples 本次会话取样轨迹（时刻 → 增益）。
 * @property stage core 显式四态。
 * @property reason Failed 携带原因；常规态为 null。
 * @property lastMark 最近一次事件处置标记。
 * @property lastHint 最近一次可读提示码；无则 null。
 * @property stats core 累计统计只读快照。
 */
data class AudiofadePreviewView(
    val envelope: FadeEnvelope?,
    val gain: Int,
    val configured: Boolean,
    val samples: List<ProbeSample>,
    val stage: FadeStage,
    val reason: String?,
    val lastMark: FadeMark,
    val lastHint: String?,
    val stats: AudiofadeStats,
)
