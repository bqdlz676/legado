package io.legado.app.audio.sfx

/**
 * 播放决策 → 用户可读短文案（纯 JVM，可离线单测）。
 *
 * 为什么存在：设置页点「音效反馈」/「音效音量」时，用户需要知道**为什么没响**——
 * 是全静、系统静音、还是音量 0 档。没有这层，降级就是"点了没反应"，等于不可达。
 *
 * 口径：放行（[SfxPlaybackDecision.PLAY]）返回 null，调用方只在被拦下时显示原因，
 * 正常发声不刷屏。
 */
object SfxPlaybackHint {

    /** 决策 → 提示文案；放行返回 null。 */
    fun of(decision: SfxPlaybackDecision): String? =
        when (decision) {
            SfxPlaybackDecision.PLAY -> null
            SfxPlaybackDecision.SKIPPED_MUTED -> "全静态，音效不发声"
            SfxPlaybackDecision.SKIPPED_UNKNOWN_ASSET -> "未知音效键，已忽略"
            SfxPlaybackDecision.SKIPPED_SILENT_ASSET -> "该动效设计为无声"
            SfxPlaybackDecision.SKIPPED_RINGER_SILENT -> "系统静音，音效降级不发声"
            SfxPlaybackDecision.SKIPPED_RINGER_VIBRATE -> "系统振动，音效降级不发声"
            SfxPlaybackDecision.SKIPPED_RINGER_UNKNOWN -> "铃声态未知，保守不发声"
            SfxPlaybackDecision.SKIPPED_VOLUME_ZERO -> "音量为 0，已静音"
            SfxPlaybackDecision.SKIPPED_NO_HOST -> "未接入播放宿主，整体静默"
        }

    /** 系统铃声态 → 设置页说明文案（三态之外的第二条降级原因）。 */
    fun ringerLabel(ringer: SfxRingerMode): String =
        when (ringer) {
            SfxRingerMode.NORMAL -> "正常响铃 · 音效按三态发声"
            SfxRingerMode.VIBRATE -> "振动 · 音效降级不发声"
            SfxRingerMode.SILENT -> "静音 · 音效降级不发声"
            SfxRingerMode.UNKNOWN -> "未知 · 保守不发声"
        }

    /**
     * 铃声态短标签（诊断行用）。
     *
     * 为什么另出一个短版：诊断行已经把「已接线 / 段数 / 三态」三件事串在一起，
     * 再塞 [ringerLabel] 那句完整说明会超出单行宽度被截断 —— 而被截掉的恰好是
     * 「不发声」这个最要紧的词。短版保证降级信息一定看得见。
     * 两者同源于 [SfxRingerMode]，不另造判据。
     */
    fun ringerShortLabel(ringer: SfxRingerMode): String =
        when (ringer) {
            SfxRingerMode.NORMAL -> "正常响铃"
            SfxRingerMode.VIBRATE -> "振动降级"
            SfxRingerMode.SILENT -> "静音降级"
            SfxRingerMode.UNKNOWN -> "铃声态未知"
        }
}
