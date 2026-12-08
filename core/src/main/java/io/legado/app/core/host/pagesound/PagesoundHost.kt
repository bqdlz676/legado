package io.legado.app.core.host.pagesound

/**
 * 翻页音效参数宿主（纯 JVM，可单测；不读系统钟，时刻由 nowMs 入参）。
 *
 * 口径：静音时音量时长归零；速度达到 950 判低俗跳音跳过；未跳音时音量 = speed / 10，
 * 时长 = 60 + speed / 5。音量与时长只出参数，宿主不执行播放。
 */
class PagesoundHost {

    /** 最近一次音效结果（不可变，外部只读）。 */
    var lastResult: SoundResult = SoundResult.Empty(reasonKey = "sound.initial")
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: PagesoundStats = PagesoundStats.Empty
        private set

    /**
     * 音效参数入口。
     *
     * @param speed 翻页速度档 0–1000，越界夹紧落 Degraded。
     * @param muted 是否静音。
     * @param sourcePresent 是否存在可用声源；无声源落 Empty。
     * @param nowMs 调用时刻毫秒入参，宿主不读取系统时钟。
     */
    fun render(speed: Int, muted: Boolean, sourcePresent: Boolean, nowMs: Long): SoundResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1, lastMs = nowMs)
        val result = when {
            speed < SOUND_SPEED_MIN -> onFailed(code = 1, reasonKey = "sound.speed.negative")
            !sourcePresent -> onEmpty()
            speed > SOUND_SPEED_MAX -> onDegraded(speed, muted)
            else -> onReady(speed, muted)
        }
        lastResult = result
        return result
    }

    private fun onReady(speed: Int, muted: Boolean): SoundResult {
        val out = outcome(speed, muted)
        accumulate(muted, out)
        stats = stats.copy(readyCount = stats.readyCount + 1)
        return SoundResult.Ready(
            speed = speed,
            volume = out.volume,
            durationMs = out.durationMs,
            skip = out.skip,
            muted = muted,
        )
    }

    private fun onDegraded(rawSpeed: Int, muted: Boolean): SoundResult {
        val speed = rawSpeed.coerceIn(SOUND_SPEED_MIN, SOUND_SPEED_MAX)
        val clampedBy = rawSpeed - SOUND_SPEED_MAX
        val out = outcome(speed, muted)
        accumulate(muted, out)
        stats = stats.copy(degradedCount = stats.degradedCount + 1)
        return SoundResult.Degraded(
            rawSpeed = rawSpeed,
            speed = speed,
            volume = out.volume,
            durationMs = out.durationMs,
            skip = out.skip,
            muted = muted,
            clampedBy = clampedBy,
        )
    }

    private fun onEmpty(): SoundResult {
        stats = stats.copy(emptyCount = stats.emptyCount + 1)
        return SoundResult.Empty(reasonKey = "sound.source.missing")
    }

    private fun onFailed(code: Int, reasonKey: String): SoundResult {
        stats = stats.copy(failedCount = stats.failedCount + 1)
        return SoundResult.Failed(code = code, reasonKey = reasonKey)
    }

    private fun accumulate(muted: Boolean, out: SoundOutcome) {
        stats = stats.copy(
            mutedCount = stats.mutedCount + if (muted) 1 else 0,
            skippedCount = stats.skippedCount + if (out.skip) 1 else 0,
            sumVolume = stats.sumVolume + out.volume.toLong(),
            sumDurationMs = stats.sumDurationMs + out.durationMs.toLong(),
        )
    }

    /** 静音优先；跳音其次；其余按速度换算音量与时长。 */
    private fun outcome(speed: Int, muted: Boolean): SoundOutcome {
        if (muted) return SoundOutcome(volume = 0, durationMs = 0, skip = false)
        if (speed >= SOUND_SKIP_SPEED) return SoundOutcome(volume = 0, durationMs = 0, skip = true)
        val volume = speed / SOUND_VOLUME_DIVISOR
        val durationMs = SOUND_DURATION_BASE_MS + speed / SOUND_DURATION_DIVISOR
        return SoundOutcome(volume = volume, durationMs = durationMs, skip = false)
    }

    private data class SoundOutcome(
        val volume: Int,
        val durationMs: Int,
        val skip: Boolean,
    )
}
