package io.legado.app.core.a2.banner2

/**
 * 一面待编排军旗的原始入列项。
 *
 * @param label 旗面文字；空白视为无字旗，占位保留不丢弃
 * @param rank 尊卑序值；越小越尊
 */
data class FlagInput(
    val label: String,
    val rank: Int,
)

/**
 * 编排后的军旗条目。
 *
 * @param label 旗面文字（原样保留，空白不剔除）
 * @param rank 尊卑序值
 * @param blank 旗面无字（去空白后为空），占位旗
 * @param tie 与另一面旗序值相同，并列
 * @param stableIndex 入列序号；平手时按此序号保持入列先后
 */
data class BannerFlag(
    val label: String,
    val rank: Int,
    val blank: Boolean,
    val tie: Boolean,
    val stableIndex: Int,
)

/**
 * 军旗编排序器：按尊卑序排旗，并列保持入列序，无字旗占位保留。
 *
 * 为什么平手不二次排序：尊卑相同的两面旗没有先后依据，重排会让同一份输入两次
 * 编排顺序漂移；稳定排序保留入列序，tie 标记外露交上层决定是否并列展布。
 */
object FlagRoster {

    /**
     * 把 [flags] 按 rank 升序编排；序值重复的条目标 tie，空白旗标 blank 但不丢弃。
     */
    fun order(flags: List<FlagInput>): List<BannerFlag> {
        val rankVotes = HashMap<Int, Int>()
        for (input in flags) {
            rankVotes[input.rank] = rankVotes.getOrDefault(input.rank, 0) + 1
        }

        val roster = flags.mapIndexed { index, input ->
            BannerFlag(
                label = input.label,
                rank = input.rank,
                blank = input.label.isBlank(),
                tie = (rankVotes[input.rank] ?: 0) > 1,
                stableIndex = index + 1,
            )
        }

        return roster.sortedWith(compareBy({ it.rank }, { it.stableIndex }))
    }
}
