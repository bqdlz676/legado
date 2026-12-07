package io.legado.app.core.host.statgazette

/** 统计卷册（gazette）模型：纯 JVM 纯数据，日期以天序号 Int 入参，不引 java.time。 */

/** 单日阅读记录；pages 不得为负。 */
data class GazetteRecord(
    val dayIndex: Int,
    val pages: Int,
)

/** 一段时间阅读汇总：总页数、活跃天数、最长连续天、活跃日日均页。 */
data class GazetteSummary(
    val totalPages: Int,
    val activeDays: Int,
    val longestStreak: Int,
    val dailyAvg: Float,
)

/** 宿主显式四态：Ready 汇总；Degraded 含合并 / 跳过；Empty 无源；Failed 全非法。 */
sealed interface GazetteStage {

    data object Ready : GazetteStage

    data object Degraded : GazetteStage

    data object Empty : GazetteStage

    data object Failed : GazetteStage
}

/** 判定标记：Ok 汇总；Degraded 有记录被合并或跳过；Invalid 全非法；EmptySource 无源。 */
enum class GazetteMark {

    Ok,
    Degraded,
    Invalid,
    EmptySource,
}

/** 状态机输入事件封闭集合。 */
sealed interface GazetteEvent {

    /** 源阅读记录就绪，替换内部全量。 */
    data class DataReady(
        val records: List<GazetteRecord>,
    ) : GazetteEvent

    /** 汇总当前记录，生成卷册快照。 */
    data object Compile : GazetteEvent

    /** 复位：清空记录与汇总；累计统计不清零。 */
    data object Reset : GazetteEvent
}
