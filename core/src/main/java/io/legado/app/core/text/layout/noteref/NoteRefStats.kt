package io.legado.app.core.text.layout.noteref

/**
 * 注号锚联动统计：注数、各格式计数、回落次数、重复登记次数、跳转成功数。
 *
 * @property noteCount 去重后留存注数（来自登记表）。
 * @property perFormat 各展示样式成串条数；未出现的样式不计入键。
 * @property fallbackCount 离开原定字表的条数（圈码超范围 / 中文数字越界降级）。
 * @property duplicatedCount 重复登记发生次数。
 * @property jumpSuccessCount 双向跳转命中累计次数。
 */
data class NoteRefStats(
    val noteCount: Int,
    val perFormat: Map<NoteMarkStyle, Int>,
    val fallbackCount: Int,
    val duplicatedCount: Int,
    val jumpSuccessCount: Int,
) {

    companion object {
        /** 空表统计：全零、空格式表，不抛空指针。 */
        val Empty: NoteRefStats = NoteRefStats(0, emptyMap(), 0, 0, 0)

        /** 由显式计数汇总；只读快照，不回写登记表与跳转器。 */
        fun of(
            registry: NoteRegistry,
            formatCounts: Map<NoteMarkStyle, Int>,
            fallbackCount: Int,
            jumpSuccessCount: Int,
        ): NoteRefStats = NoteRefStats(
            noteCount = registry.size(),
            perFormat = formatCounts,
            fallbackCount = fallbackCount,
            duplicatedCount = registry.duplicatedCount,
            jumpSuccessCount = jumpSuccessCount,
        )
    }
}

/**
 * 逐条记录成串结果的统计累加器；排注过程中每格式化一条注号记一次，
 * 收尾一次 [build] 出快照。为什么单独成器：格式计数与回落计数必须随成串现场
 * 同步累加，不能事后再扫一遍展示串反推样式。
 */
class NoteRefStatsBuilder {

    private val formatCounts = mutableMapOf<NoteMarkStyle, Int>()
    private var fallbackCount = 0

    /** 记录一条注号成串结果。 */
    fun record(style: NoteMarkStyle, mark: FormattedMark) {
        formatCounts[style] = (formatCounts[style] ?: 0) + 1
        if (mark.fallback) fallbackCount += 1
    }

    /** 出统计快照；跳转成功数取 [jump] 当前累计，登记表取留存去重数。 */
    fun build(registry: NoteRegistry, jump: NoteJump? = null): NoteRefStats = NoteRefStats.of(
        registry = registry,
        formatCounts = formatCounts.toMap(),
        fallbackCount = fallbackCount,
        jumpSuccessCount = jump?.jumpSuccessCount ?: 0,
    )
}
