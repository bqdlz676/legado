package io.legado.app.core.text.layout.rhythm

/**
 * 版面位置：卷首 / 章首 / 章中 / 章末。
 *
 * 〔位置语义〕卷首是全书开篇气势位；章首、章末是一章两端的呼吸位；章中是连续正文段。
 * 位置只做偏向性修正，不直接定档，最终档由密度基线叠加位置偏向与注图收紧裁决。
 */
enum class Position {
    VOLUME_OPEN,
    CHAPTER_OPEN,
    CHAPTER_MID,
    CHAPTER_END,
}

/**
 * 定档阈值注入集。
 *
 * 〔口径〕阈值为密度量绝对值（每页计数），可由接线层按书目调校；默认值只适配一般古籍排版。
 */
data class RhythmConfig(
    val linesLooseMax: Double = DEFAULT_LINES_LOOSE_MAX,
    val linesDenseMin: Double = DEFAULT_LINES_DENSE_MIN,
    val noteHigh: Double = DEFAULT_NOTE_HIGH,
    val figureHigh: Double = DEFAULT_FIGURE_HIGH,
) {

    companion object {
        const val DEFAULT_LINES_LOOSE_MAX = 14.0
        const val DEFAULT_LINES_DENSE_MIN = 24.0
        const val DEFAULT_NOTE_HIGH = 3.0
        const val DEFAULT_FIGURE_HIGH = 1.0
    }
}

/**
 * 一页（一段）节奏裁决回执。
 *
 * 〔回执口径〕[breathing] 为最终档，[profile] 为对应倍数集；[tightened] 标明注密与图密同时高位被收一档；
 * [reason] 为封闭原因码，供统计回放；密度缺失时 [density] 为 null，落常档兜底。
 */
data class RhythmDecision(
    val position: Position,
    val density: Density?,
    val breathing: Breathing,
    val profile: RhythmProfile,
    val tightened: Boolean,
    val reason: String,
)

/**
 * 节奏定档：密度基线 → 位置偏向 → 卷首兜底 → 注图收紧。
 *
 * 〔定档口径〕
 * - 基线：每页行数低于 [RhythmConfig.linesLooseMax] 落疏档，高于 [RhythmConfig.linesDenseMin] 落密档，之间落常档。
 * - 位置偏向：章首、章末在基线上松一档（章末必须疏于章中）；章中沿用基线；卷首只做兜底不强抬疏档。
 * - 卷首兜底：卷首不得落密档（至少常），守住开篇留白气势；被收紧规则压到密档时回钳到常档。
 * - 注图收紧：每页注数与图数同时达到高位阈值时紧一档并标 [RhythmDecision.tightened]；已在密档不再下越。
 * - 空密度（页数 0）：落常档，原因 `empty`，不做阈值比较。
 *
 * 本件纯函数：不持历史、不回写排版；整章逐页裁决后交 [Smoothness] 拉平相邻跳变。
 */
object RhythmPlanner {

    /** 按密度与位置定一档；密度缺失落常档兜底。 */
    fun plan(
        density: Density?,
        position: Position,
        config: RhythmConfig = RhythmConfig(),
    ): RhythmDecision {
        if (density == null) {
            return RhythmDecision(
                position = position,
                density = null,
                breathing = Breathing.NORMAL,
                profile = RhythmProfile.NORMAL_PROFILE,
                tightened = false,
                reason = "empty",
            )
        }

        val base = baseTier(density.linesPerPage, config)
        val biased = biasByPosition(base, position)
        val afterFloor = floorVolumeOpen(position, biased)

        val bothHigh = density.notesPerPage >= config.noteHigh &&
            density.figuresPerPage >= config.figureHigh
        val tightened = bothHigh
        val afterTighten = if (bothHigh) afterFloor.tighter() else afterFloor
        val finalTier = floorVolumeOpen(position, afterTighten)

        val reason = when {
            bothHigh -> "note-figure-dense"
            position == Position.CHAPTER_END -> "chapter-end-loose"
            position == Position.CHAPTER_OPEN -> "chapter-open-loose"
            position == Position.VOLUME_OPEN -> "volume-open"
            else -> "body"
        }
        return RhythmDecision(
            position = position,
            density = density,
            breathing = finalTier,
            profile = RhythmProfile.defaultsFor(finalTier),
            tightened = tightened,
            reason = reason,
        )
    }

    /** 行数密度基线：疏 / 常 / 密三档。 */
    private fun baseTier(linesPerPage: Double, config: RhythmConfig): Breathing = when {
        linesPerPage <= config.linesLooseMax -> Breathing.SPARSE
        linesPerPage >= config.linesDenseMin -> Breathing.DENSE
        else -> Breathing.NORMAL
    }

    /** 位置偏向：章首、章末松一档；卷首、章中沿用基线。 */
    private fun biasByPosition(base: Breathing, position: Position): Breathing = when (position) {
        Position.CHAPTER_OPEN, Position.CHAPTER_END -> base.looser()
        Position.VOLUME_OPEN, Position.CHAPTER_MID -> base
    }

    /** 卷首兜底：密档回钳到常档；其余位置与档位原样返回。 */
    private fun floorVolumeOpen(position: Position, tier: Breathing): Breathing =
        if (position == Position.VOLUME_OPEN && tier == Breathing.DENSE) Breathing.NORMAL else tier
}
