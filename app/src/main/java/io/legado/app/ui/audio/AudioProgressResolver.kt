package io.legado.app.ui.audio

/**
 * 听书断点续播位置恢复判定纯函数内核（纯 JVM，无平台 / 时钟 / 数据库依赖）。
 *
 * 为什么存在：[AudioProgressState]（同包）钉结论类型；本件把四类数值判定收成无状态纯函数：
 * 章节内偏移 ↔ 全局时间轴互转、越界偏移确定性夹取、倍速变更后流逝时长重算、章节切换偏移
 * 归零。同一输入两次调用逐字段一致：不读时钟、不用随机数、不持有可变累积态。
 *
 * 〔常量锚点〕倍速档位区间沿用既有播放链路：
 * `app/src/main/java/io/legado/app/model/AudioPlay.kt:693`
 * `val clampedSpeed = speed.coerceIn(0.5f, 3.0f)`。本内核只判「倍速是否可受理
 * （>0 且有限）」；落在档位外的倍速交接线层夹取，内核不替调用方选档。章节数硬上限规格
 * 未给音频域锚点，[MAX_CHAPTER_COUNT] 为兜底护栏；章节序号越界主判据仍是时长表规模，
 * 待 B 段对齐规格。听书文本字符上限见
 * `core/src/main/java/io/legado/app/core/lang/TextNormalizer.kt:59`
 * `MAX_INPUT_LENGTH = 2_000_000`，本件不消费该阈值，仅作域内回源。
 *
 * 〔边界口径〕六类边界见 [AudioProgressBoundary]；所有非法输入走
 * [AudioProgressVerdict.Rejected] 或 [ChapterSwitchDecision.Rejected]，
 * 禁 null、禁静默降级。
 */
object AudioProgressResolver {

    /** 倍速档位下限（锚 AudioPlay.kt:693）。 */
    const val SPEED_FLOOR: Float = 0.5f

    /** 倍速档位上限（锚 AudioPlay.kt:693）。 */
    const val SPEED_CEIL: Float = 3.0f

    /**
     * 章节数兜底护栏（规格未给音频域章节数硬上限）：仅挡住异常膨胀入参；章节序号越界
     * 主判据为时长表 `chapters.size`，本常量不放宽序号校验。
     */
    const val MAX_CHAPTER_COUNT: Int = 100_000

    /** 基准倍速：未知倍速留痕时按 1f 记，不参与播放控制。 */
    const val BASELINE_SPEED: Float = 1f

    /**
     * 受理一张断点快照：校验总时长、章节序号、章节长、偏移、倍速，通过后给出全局位置。
     *
     * @param chapterIndex 章节序号。
     * @param chapters 各章节媒体时长表（ms），序号与章节序号对齐。
     * @param offsetMs 章节内偏移（ms）。
     * @param speed 断点记录时的倍速，随结论留痕，不参与时间轴换算。
     */
    fun resolveResume(
        chapterIndex: Int,
        chapters: List<Long>,
        offsetMs: Long,
        speed: Float,
    ): AudioProgressVerdict {
        rejectIfTotalInvalid(chapters)?.let { return it }
        rejectIfIndexOutOfRange(chapterIndex, chapters.size)?.let { return it }
        val length = chapters[chapterIndex]
        if (length <= 0L) {
            return AudioProgressVerdict.Rejected(
                AudioProgressBoundary.TOTAL_DURATION_INVALID,
                "章节 $chapterIndex 时长非法：${length}ms",
            )
        }
        rejectIfOffsetInvalid(offsetMs, length)?.let { return it }
        rejectIfSpeedInvalid(speed, "断点")?.let { return it }
        val prefix = chapters.subList(0, chapterIndex).sum()
        val point = AudioProgressPoint(chapterIndex, offsetMs, speed)
        return AudioProgressVerdict.Accepted(
            point = point,
            globalMs = prefix + offsetMs,
            notes = emptyList(),
        )
    }

    /**
     * 章节内偏移 → 全局时间轴位置（ms）。倍速不参与全局换算，结论按基准档留痕。
     */
    fun toGlobalMs(
        chapterIndex: Int,
        chapters: List<Long>,
        offsetMs: Long,
    ): AudioProgressVerdict {
        rejectIfTotalInvalid(chapters)?.let { return it }
        rejectIfIndexOutOfRange(chapterIndex, chapters.size)?.let { return it }
        val length = chapters[chapterIndex]
        rejectIfOffsetInvalid(offsetMs, length)?.let { return it }
        val prefix = chapters.subList(0, chapterIndex).sum()
        val point = AudioProgressPoint(chapterIndex, offsetMs, BASELINE_SPEED)
        return AudioProgressVerdict.Accepted(
            point = point,
            globalMs = prefix + offsetMs,
            notes = listOf("倍速未参与全局位置换算，按基准 ${BASELINE_SPEED}x 留痕"),
        )
    }

    /**
     * 全局时间轴位置 → 章节内断点。定位规则：按章节时长顺序累计，落在首个满足
     * `累计起点 ≤ globalMs < 累计终点` 的章节内；末章兜底吸收等于总时长的边界点。
     */
    fun toLocal(globalMs: Long, chapters: List<Long>): AudioProgressVerdict {
        rejectIfTotalInvalid(chapters)?.let { return it }
        val total = chapters.sum()
        if (globalMs < 0L) {
            return AudioProgressVerdict.Rejected(
                AudioProgressBoundary.OFFSET_NEGATIVE,
                "全局位置为负：${globalMs}ms",
            )
        }
        if (globalMs > total) {
            return AudioProgressVerdict.Rejected(
                AudioProgressBoundary.OFFSET_OVER_CHAPTER,
                "全局位置 ${globalMs}ms 超过总时长 ${total}ms",
            )
        }
        var acc = 0L
        var index = 0
        while (index < chapters.size) {
            val length = chapters[index]
            val end = acc + length
            val isLast = index == chapters.lastIndex
            if (globalMs < end || isLast) {
                val local = globalMs - acc
                val point = AudioProgressPoint(index, local, BASELINE_SPEED)
                return AudioProgressVerdict.Accepted(
                    point = point,
                    globalMs = globalMs,
                    notes = listOf("倍速未参与本地定位，按基准 ${BASELINE_SPEED}x 留痕"),
                )
            }
            acc = end
            index += 1
        }
        return AudioProgressVerdict.Rejected(
            AudioProgressBoundary.TOTAL_DURATION_INVALID,
            "全局位置 $globalMs ms 定位失败，时长表合计 ${total}ms",
        )
    }

    /**
     * 把偏移确定性夹取到 `[0, 章节长]`：负偏移夹取下界 0，超章长夹取上界章节长，
     * 区间内原值回传。夹取方向与原始值一并留痕；章节长为负走拒绝态。
     */
    fun clampOffset(offsetMs: Long, chapterLengthMs: Long): AudioProgressVerdict {
        if (chapterLengthMs < 0L) {
            return AudioProgressVerdict.Rejected(
                AudioProgressBoundary.TOTAL_DURATION_INVALID,
                "章节长为负：${chapterLengthMs}ms",
            )
        }
        if (offsetMs < 0L) {
            return AudioProgressVerdict.Clamped(
                originalOffsetMs = offsetMs,
                chapterLengthMs = chapterLengthMs,
                clampedOffsetMs = 0L,
                notes = listOf("负偏移夹取下界 0ms"),
            )
        }
        if (offsetMs > chapterLengthMs) {
            return AudioProgressVerdict.Clamped(
                originalOffsetMs = offsetMs,
                chapterLengthMs = chapterLengthMs,
                clampedOffsetMs = chapterLengthMs,
                notes = listOf("超章长夹取上限 ${chapterLengthMs}ms"),
            )
        }
        return AudioProgressVerdict.Clamped(
            originalOffsetMs = offsetMs,
            chapterLengthMs = chapterLengthMs,
            clampedOffsetMs = offsetMs,
            notes = listOf("偏移在章节区间内，未夹取"),
        )
    }

    /**
     * 倍速变更后位置重算。口径：断点按「播放流逝时长」记账，媒体位置 = 流逝时长 / 原速，
     * 新流逝时长 = 媒体位置 × 新速。若断点存的是播放器媒体位置口径（倍速切换不改变媒体
     * 位置），调用方不应走本函数。原速 / 新速为 0、为负或非有限值，或流逝时长为负，
     * 一律拒绝。
     */
    fun recomputeOnSpeedChange(
        savedElapsedMs: Long,
        oldSpeed: Float,
        newSpeed: Float,
    ): AudioProgressVerdict {
        if (savedElapsedMs < 0L) {
            return AudioProgressVerdict.Rejected(
                AudioProgressBoundary.OFFSET_NEGATIVE,
                "流逝时长为负：${savedElapsedMs}ms",
            )
        }
        rejectIfSpeedInvalid(oldSpeed, "原速")?.let { return it }
        rejectIfSpeedInvalid(newSpeed, "新速")?.let { return it }
        val mediaOffsetMs = Math.round(savedElapsedMs.toDouble() / oldSpeed).toLong()
        val newElapsedMs = Math.round(mediaOffsetMs.toDouble() * newSpeed)
        return AudioProgressVerdict.SpeedAdjusted(
            savedElapsedMs = savedElapsedMs,
            mediaOffsetMs = mediaOffsetMs,
            newElapsedMs = newElapsedMs,
            oldSpeed = oldSpeed,
            newSpeed = newSpeed,
            notes = listOf("流逝时长口径：媒体位置 = 原流逝 / 原速；新流逝 = 媒体位置 × 新速"),
        )
    }

    /**
     * 章节切换判定：同章保留偏移；前进章偏移归零；目标序号小于当前序号判跨章回跳拒绝；
     * 序号越界拒绝。偏移为负一并拒绝，不替调用方清洗。
     */
    fun switchChapter(
        currentIndex: Int,
        targetIndex: Int,
        chapterCount: Int,
        keepOffsetMs: Long,
    ): ChapterSwitchDecision {
        if (chapterCount <= 0) {
            return ChapterSwitchDecision.Rejected(
                AudioProgressBoundary.TOTAL_DURATION_INVALID,
                "章节数非法：$chapterCount",
            )
        }
        if (keepOffsetMs < 0L) {
            return ChapterSwitchDecision.Rejected(
                AudioProgressBoundary.OFFSET_NEGATIVE,
                "保留偏移为负：${keepOffsetMs}ms",
            )
        }
        if (currentIndex < 0 || currentIndex >= chapterCount) {
            return ChapterSwitchDecision.Rejected(
                AudioProgressBoundary.CHAPTER_INDEX_OUT_OF_RANGE,
                "当前章节 $currentIndex 越界：区间 [0, $chapterCount)",
            )
        }
        if (targetIndex < 0 || targetIndex >= chapterCount) {
            return ChapterSwitchDecision.Rejected(
                AudioProgressBoundary.CHAPTER_INDEX_OUT_OF_RANGE,
                "目标章节 $targetIndex 越界：区间 [0, $chapterCount)",
            )
        }
        if (targetIndex < currentIndex) {
            return ChapterSwitchDecision.Rejected(
                AudioProgressBoundary.CROSS_CHAPTER_BACK,
                "跨章回跳：$currentIndex → $targetIndex，需调用方显式确认",
            )
        }
        if (targetIndex == currentIndex) {
            return ChapterSwitchDecision.SameChapter(keepOffsetMs)
        }
        return ChapterSwitchDecision.ForwardChapter(targetIndex, 0L)
    }

    private fun rejectIfTotalInvalid(chapters: List<Long>): AudioProgressVerdict.Rejected? {
        if (chapters.isEmpty()) {
            return AudioProgressVerdict.Rejected(
                AudioProgressBoundary.TOTAL_DURATION_INVALID,
                "章节时长表为空，总时长不可判定",
            )
        }
        if (chapters.size > MAX_CHAPTER_COUNT) {
            return AudioProgressVerdict.Rejected(
                AudioProgressBoundary.TOTAL_DURATION_INVALID,
                "章节数 ${chapters.size} 超兜底护栏 $MAX_CHAPTER_COUNT",
            )
        }
        val total = chapters.sum()
        if (total <= 0L) {
            return AudioProgressVerdict.Rejected(
                AudioProgressBoundary.TOTAL_DURATION_INVALID,
                "总时长非法：${total}ms",
            )
        }
        return null
    }

    private fun rejectIfIndexOutOfRange(
        index: Int,
        count: Int,
    ): AudioProgressVerdict.Rejected? {
        if (index < 0 || index >= count) {
            return AudioProgressVerdict.Rejected(
                AudioProgressBoundary.CHAPTER_INDEX_OUT_OF_RANGE,
                "章节序号 $index 越界：区间 [0, $count)",
            )
        }
        return null
    }

    private fun rejectIfOffsetInvalid(
        offsetMs: Long,
        chapterLengthMs: Long,
    ): AudioProgressVerdict.Rejected? {
        if (offsetMs < 0L) {
            return AudioProgressVerdict.Rejected(
                AudioProgressBoundary.OFFSET_NEGATIVE,
                "章节内偏移为负：${offsetMs}ms",
            )
        }
        if (offsetMs > chapterLengthMs) {
            return AudioProgressVerdict.Rejected(
                AudioProgressBoundary.OFFSET_OVER_CHAPTER,
                "偏移 ${offsetMs}ms 超过章节长 ${chapterLengthMs}ms",
            )
        }
        return null
    }

    private fun rejectIfSpeedInvalid(
        speed: Float,
        tag: String,
    ): AudioProgressVerdict.Rejected? {
        if (speed.isNaN() || speed.isInfinite() || speed <= 0f) {
            return AudioProgressVerdict.Rejected(
                AudioProgressBoundary.SPEED_INVALID,
                "$tag 倍速非法：$speed",
            )
        }
        return null
    }
}
