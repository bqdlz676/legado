package io.legado.app.ui.config.preview

import io.legado.app.core.host.ttsvoice.TtsvoiceHost
import io.legado.app.core.host.ttsvoice.TtsvoiceStats
import io.legado.app.core.host.ttsvoice.VoiceCandidate
import io.legado.app.core.host.ttsvoice.VoiceChoice
import io.legado.app.core.host.ttsvoice.VoiceEvent
import io.legado.app.core.host.ttsvoice.VoiceMark
import io.legado.app.core.host.ttsvoice.VoiceStage

/**
 * 音色候选匹配桥（纯 JVM，无 Android / Compose 依赖）。
 *
 * 职责边界：
 *  - 只把语种 / 性别偏好翻译成 core `ttsvoice` 事件；精确命中 → 同语种任意性别 →
 *    候选表首条回退的排序口径全部收口在 [TtsvoiceHost]，本桥不复制匹配规则。
 *  - 对照口径：app 既有朗读链路（help/TTS.kt）直接用系统 TextToSpeech 默认引擎音色，
 *    HTTP 朗读源按配置表取音，没有「语种 + 性别偏好 → 候选排序」这一层；本面板只展示
 *    core 候选排序结果与差别说明，不改写既有朗读链路。
 */
class TtsvoicePreviewBridge(
    private val host: TtsvoiceHost = TtsvoiceHost(),
) {

    /** 载入候选音色表；允许空表，空表匹配时 core 落 Empty。 */
    fun loadCandidates(candidates: List<VoiceCandidate>) {
        host.dispatch(VoiceEvent.LoadCandidates(candidates))
    }

    /** 按语种与性别偏好匹配一次；[nowMs] 由面板传入，core 不读系统钟。 */
    fun match(language: String, gender: String, nowMs: Long = 0L) {
        host.dispatch(VoiceEvent.Match(language, gender, nowMs))
    }

    /** 复位到初始快照（累计统计不清零）。 */
    fun reset() {
        host.dispatch(VoiceEvent.Reset)
    }

    /** 当前匹配快照只读视图。 */
    fun snapshot(): TtsvoicePreviewView {
        val state = host.state
        return TtsvoicePreviewView(
            candidates = state.candidates,
            chosen = state.chosen,
            language = state.language,
            gender = state.gender,
            loaded = state.loaded,
            stage = host.stage,
            reason = host.reason,
            lastMark = host.lastMark,
            lastHint = host.lastHint,
            stats = host.stats,
        )
    }

    companion object {

        /** 面板示例候选表（app 侧演示数据，不回写 core、不替代系统引擎枚举）。 */
        val SampleCandidates: List<VoiceCandidate> = listOf(
            VoiceCandidate(voiceId = "zh-male", language = "zh", gender = "male", label = "中文男声"),
            VoiceCandidate(voiceId = "zh-female", language = "zh", gender = "female", label = "中文女声"),
            VoiceCandidate(voiceId = "en-male", language = "en", gender = "male", label = "英文男声"),
        )
    }
}

/**
 * 一帧音色匹配对照视图（app 上屏模型，纯数据）。
 *
 * @property candidates 当前候选表。
 * @property chosen 命中结果；未匹配为 null。
 * @property language 最近一次偏好语种。
 * @property gender 最近一次偏好性别。
 * @property loaded 候选表是否已载入。
 * @property stage core 显式四态。
 * @property reason Failed 携带原因；常规态为 null。
 * @property lastMark 最近一次事件处置标记。
 * @property lastHint 最近一次可读提示码；无则 null。
 * @property stats core 累计统计只读快照。
 */
data class TtsvoicePreviewView(
    val candidates: List<VoiceCandidate>,
    val chosen: VoiceChoice?,
    val language: String,
    val gender: String,
    val loaded: Boolean,
    val stage: VoiceStage,
    val reason: String?,
    val lastMark: VoiceMark,
    val lastHint: String?,
    val stats: TtsvoiceStats,
)
