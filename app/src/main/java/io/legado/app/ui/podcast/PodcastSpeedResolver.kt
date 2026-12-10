package io.legado.app.ui.podcast

import kotlin.math.abs

/**
 * 播客速度档位与快进快退间隔判定纯函数内核（纯 JVM，无平台 / 时钟 / 数据库依赖）。
 *
 * 为什么存在：[PodcastSpeedState]（同包）钉结论类型；本件把「档位表校验 → 速度合法性 →
 * 时长 / 位置合法性 → 事件间隔校验 → 档位步进或表内夹取 → 位置夹取」收成无状态纯函数。
 * 同一输入两次调用逐字段一致：不读时钟、不用随机数、不持有可变累积态。
 *
 * 〔常量锚点〕倍速可受理口径沿用既有播放链路：
 * `app/src/main/java/io/legado/app/model/AudioPlay.kt:693`
 * `val clampedSpeed = speed.coerceIn(0.5f, 3.0f)`；本内核只判「倍速是否可受理
 * （>0 且有限）」，表内夹取与步进由本件按入参档位表完成。基准倍速 [BASELINE_SPEED]
 * 与既有音频内核 `AudioProgressResolver.BASELINE_SPEED` 同口径。
 *
 * 〔边界口径〕六类边界见 [PodcastSpeedBoundary]；所有非法输入走
 * [PodcastSpeedVerdict.Rejected]，越界位置走 [PodcastSpeedVerdict.Clamped]，
 * 禁 null、禁静默降级。
 */
object PodcastSpeedResolver {

    /** 基准倍速：未显式档位时按 1f 记，不参与播放控制。 */
    const val BASELINE_SPEED: Float = 1f

    /**
     * 受理一次播放判定：校验档位表、当前速度、总时长、当前位置与事件间隔，给出新速度与新位置。
     *
     * @param currentSpeed 当前播放倍速（Float）；必须大于 0 且有限。
     * @param currentPositionMs 当前播放位置（媒体毫秒，Long）；不得为负。
     * @param totalDurationMs 媒体总时长（媒体毫秒，Long）；必须大于 0。
     * @param event 判定事件：驻留 / 升档 / 降档 / 快进 / 快退。
     * @param speedTable 速度档位表（按升序排列的倍速档位）；不得为空。
     */
    fun resolve(
        currentSpeed: Float,
        currentPositionMs: Long,
        totalDurationMs: Long,
        event: PodcastSpeedEvent,
        speedTable: List<Float>,
    ): PodcastSpeedVerdict {
        rejectIfTableEmpty(speedTable)?.let { return it }
        rejectIfTableEntryInvalid(speedTable)?.let { return it }
        rejectIfSpeedInvalid(currentSpeed)?.let { return it }
        if (totalDurationMs <= 0L) {
            return PodcastSpeedVerdict.Rejected(
                PodcastSpeedBoundary.DURATION_MISSING,
                "总时长缺失：${totalDurationMs}ms",
            )
        }
        if (currentPositionMs < 0L) {
            return PodcastSpeedVerdict.Rejected(
                PodcastSpeedBoundary.POSITION_NEGATIVE,
                "当前位置为负：${currentPositionMs}ms",
            )
        }
        val intervalMs = intervalOf(event)
        rejectIfIntervalInvalid(intervalMs, totalDurationMs)?.let { return it }

        val speedIndex = locateIndex(currentSpeed, speedTable)
        stepOutOfRange(event, speedTable, speedIndex)?.let { return it }
        val newSpeed = resolvedSpeed(event, speedTable, speedIndex)

        val rawPosition = when (event) {
            is PodcastSpeedEvent.SkipForward -> currentPositionMs + event.intervalMs
            is PodcastSpeedEvent.SkipBackward -> currentPositionMs - event.intervalMs
            else -> currentPositionMs
        }
        val speedNote = speedNote(event, newSpeed)
        return clampPosition(rawPosition, totalDurationMs, newSpeed, speedNote)
    }

    /** 取事件携带的间隔；非步进事件回 null。 */
    private fun intervalOf(event: PodcastSpeedEvent): Long? = when (event) {
        is PodcastSpeedEvent.SkipForward -> event.intervalMs
        is PodcastSpeedEvent.SkipBackward -> event.intervalMs
        else -> null
    }

    /** 档位越界拒绝：升档已在表尾、降档已在表首；内核不替调用方循环回绕。 */
    private fun stepOutOfRange(
        event: PodcastSpeedEvent,
        table: List<Float>,
        index: Int,
    ): PodcastSpeedVerdict.Rejected? = when (event) {
        is PodcastSpeedEvent.CycleUp -> {
            if (index >= table.lastIndex) {
                PodcastSpeedVerdict.Rejected(
                    PodcastSpeedBoundary.STEP_OUT_OF_RANGE,
                    "已在表尾 ${table[table.lastIndex]}x，无可升档位",
                )
            } else {
                null
            }
        }
        is PodcastSpeedEvent.CycleDown -> {
            if (index <= 0) {
                PodcastSpeedVerdict.Rejected(
                    PodcastSpeedBoundary.STEP_OUT_OF_RANGE,
                    "已在表首 ${table[0]}x，无可降档位",
                )
            } else {
                null
            }
        }
        else -> null
    }

    /** 档位归位：步进取相邻档；驻留与快进快退按最近档归位。 */
    private fun resolvedSpeed(
        event: PodcastSpeedEvent,
        table: List<Float>,
        index: Int,
    ): Float = when (event) {
        is PodcastSpeedEvent.CycleUp -> table[index + 1]
        is PodcastSpeedEvent.CycleDown -> table[index - 1]
        else -> table[index]
    }

    /** 位置确定性夹取到 `[0, 总时长]`；区间内原值回传，越界方向随原始值留痕。 */
    private fun clampPosition(
        rawPositionMs: Long,
        totalDurationMs: Long,
        newSpeed: Float,
        speedNote: String,
    ): PodcastSpeedVerdict {
        if (rawPositionMs > totalDurationMs) {
            return PodcastSpeedVerdict.Clamped(
                newSpeed = newSpeed,
                newPositionMs = totalDurationMs,
                originalPositionMs = rawPositionMs,
                notes = listOf<String>(speedNote, "位置超总时长，夹取上界 ${totalDurationMs}ms"),
            )
        }
        if (rawPositionMs < 0L) {
            return PodcastSpeedVerdict.Clamped(
                newSpeed = newSpeed,
                newPositionMs = 0L,
                originalPositionMs = rawPositionMs,
                notes = listOf<String>(speedNote, "位置低于起点，夹取下界 0ms"),
            )
        }
        return PodcastSpeedVerdict.Accepted(
            newSpeed = newSpeed,
            newPositionMs = rawPositionMs,
            notes = listOf<String>(speedNote, "位置在时长区间内，未夹取"),
        )
    }

    /** 速度留痕口径：步进事件记档位去向，其余记表内归位结果。 */
    private fun speedNote(event: PodcastSpeedEvent, newSpeed: Float): String = when (event) {
        is PodcastSpeedEvent.CycleUp -> "档位升到 ${newSpeed}x"
        is PodcastSpeedEvent.CycleDown -> "档位降到 ${newSpeed}x"
        else -> "速度按档位表归位 ${newSpeed}x"
    }

    /** 定位当前速度在表内的档位序号；不在表内时按最近档归位，并列相邻取较前者。 */
    private fun locateIndex(speed: Float, table: List<Float>): Int {
        var bestIndex = 0
        var bestDiff = abs(table[0] - speed)
        var cursor = 1
        while (cursor < table.size) {
            val diff = abs(table[cursor] - speed)
            if (diff < bestDiff) {
                bestIndex = cursor
                bestDiff = diff
            }
            cursor += 1
        }
        return bestIndex
    }

    private fun rejectIfTableEmpty(table: List<Float>): PodcastSpeedVerdict.Rejected? {
        if (table.isEmpty()) {
            return PodcastSpeedVerdict.Rejected(
                PodcastSpeedBoundary.SPEED_TABLE_EMPTY,
                "速度档位表为空，无档可夹、无档可步进",
            )
        }
        return null
    }

    private fun rejectIfTableEntryInvalid(table: List<Float>): PodcastSpeedVerdict.Rejected? {
        table.forEach { entry ->
            if (!entry.isFinite() || entry <= 0f) {
                return PodcastSpeedVerdict.Rejected(
                    PodcastSpeedBoundary.SPEED_INVALID,
                    "档位表条目非法：$entry",
                )
            }
        }
        return null
    }

    private fun rejectIfSpeedInvalid(speed: Float): PodcastSpeedVerdict.Rejected? {
        if (!speed.isFinite() || speed <= 0f) {
            return PodcastSpeedVerdict.Rejected(
                PodcastSpeedBoundary.SPEED_INVALID,
                "倍速非法：$speed",
            )
        }
        return null
    }

    private fun rejectIfIntervalInvalid(
        intervalMs: Long?,
        totalDurationMs: Long,
    ): PodcastSpeedVerdict.Rejected? {
        if (intervalMs == null) {
            return null
        }
        if (intervalMs <= 0L) {
            return PodcastSpeedVerdict.Rejected(
                PodcastSpeedBoundary.SKIP_INTERVAL_INVALID,
                "步进间隔非法：${intervalMs}ms",
            )
        }
        if (intervalMs > totalDurationMs) {
            return PodcastSpeedVerdict.Rejected(
                PodcastSpeedBoundary.SKIP_INTERVAL_EXCEEDS_DURATION,
                "间隔 ${intervalMs}ms 大于总时长 ${totalDurationMs}ms",
            )
        }
        return null
    }
}
