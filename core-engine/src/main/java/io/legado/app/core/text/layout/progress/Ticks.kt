package io.legado.app.core.text.layout.progress

import kotlin.math.roundToLong

/**
 * 书口刻度：把全书行世界映射成刻度位置；常规刻度均分全书，章界刻度单列。
 *
 * 〔退化口径〕请求刻度数 ≥ 总行数时，常规刻度退化为逐行（每行一刻），避免密集到重复落点；
 * 空书两表皆空，不抛。章界刻度取每章首行（含第 0 章首行 0），条数恒等于章数；
 * 空章的章界与上一章界重合，重合点保留不去重，以保证条数对账等于章数。
 *
 * @property regular 常规刻度行序号，单调不减、相邻重复已去重。
 * @property chapterBoundaries 章界刻度行序号，按章序单列。
 */
data class Ticks(
    val regular: List<Int>,
    val chapterBoundaries: List<Int>,
) {
    /** 刻度总数（常规 + 章界）。 */
    val size: Int get() = regular.size + chapterBoundaries.size

    companion object {
        /** 按 [tickCount] 求刻度；[tickCount] ≤0 时常规表空，章界表照常出。 */
        fun of(tape: BookTape, tickCount: Int): Ticks {
            val total = tape.totalLines
            if (total == 0) return Ticks(emptyList(), emptyList())

            val boundaries = List(tape.chapterCount) { tape.startLine(it) }
            if (tickCount <= 0) return Ticks(emptyList(), boundaries)

            val regular: List<Int> = when {
                // 刻度数多于（含等于）总行数：退化为逐行刻度。
                tickCount >= total -> (0 until total).toList()
                tickCount == 1 -> listOf(0)
                else -> {
                    val span = total - 1
                    (0 until tickCount)
                        .map { k -> (k.toDouble() * span / (tickCount - 1)).roundToLong().toInt() }
                        .distinct()
                }
            }
            return Ticks(regular, boundaries)
        }
    }
}
