package io.legado.app.core.host.steepagestep

import kotlin.math.max
import kotlin.math.min

/**
 * 出汤落阶汇总：累计判定次数、各阶分布、平均水温、最近一阶、相邻阶推进与动作分布。
 *
 * 为什么独立成类：Host 只管单次落阶，跨多次判定的分布由 Stats 持有；
 * 清统计不影响下一次落阶。内存纯累计，不做 IO，不读时钟。
 */
class SteepagestepStats {

    /** 累计判定条数（含非法）。 */
    var eventTotal: Int = 0
        private set

    /** 合法落阶条数。 */
    var okCount: Int = 0
        private set

    /** 非法条数。 */
    var invalidCount: Int = 0
        private set

    /** 合法温度累计，用于求均值；非法不计入，避免 NaN/越界值污染均值。 */
    private var tempSum: Double = 0.0

    /** 合法条目中最高水温；无记录为 0.0。 */
    var hottest: Double = 0.0
        private set

    /** 合法条目中最低水温；无记录为 0.0。 */
    var coldest: Double = 0.0
        private set

    /** 各阶计数；键为五阶枚举，未出现的阶取 0。 */
    private val stageCounts: MutableMap<SteepStage, Int> = mutableMapOf()

    /** 各动作计数：回看这批候汤里注水/候汤/出汤各占多少。 */
    private val actionCounts: MutableMap<StageAction, Int> = mutableMapOf()

    /** 相邻阶推进计数：键为“前阶->后阶”，用于看候汤路径是否连贯。 */
    private val transitionCounts: MutableMap<String, Int> = mutableMapOf()

    /** 到顶阶（腾波）次数：可出汤的条目数。 */
    var boilingCount: Int = 0
        private set

    /** 仍在候汤（初沸/蟹眼）次数：尚未到可注汤阶段。 */
    var waitingCount: Int = 0
        private set

    /** 合法条目阶序序号累计，用于求平均候汤进度。 */
    private var ordinalSum: Int = 0

    /** 上一条合法落阶，用于拼相邻推进；无前置为 null 语义用 null 字段表达。 */
    private var lastValidStage: SteepStage? = null

    /** 最近一次合法落阶；无记录时为 CHU_FEI 占位并由 hasRecords 区分。 */
    var lastStage: SteepStage = SteepStage.CHU_FEI
        private set

    private val hostProbe = SteepagestepHost()

    /**
     * 记录一条落阶结果。同一条结果重复 record 会重复计数，本类不做指纹去重；
     * 跨批次同值温度本就应当分别计入。
     */
    fun record(result: StageResult) {
        eventTotal += 1
        if (result.valid) {
            okCount += 1
            tempSum += result.tempC
            hottest = if (hottest == 0.0) result.tempC else max(hottest, result.tempC)
            coldest = if (coldest == 0.0) result.tempC else min(coldest, result.tempC)
            stageCounts[result.stage] = (stageCounts[result.stage] ?: 0) + 1
            val action = hostProbe.actionOf(result.stage)
            actionCounts[action] = (actionCounts[action] ?: 0) + 1
            ordinalSum += result.ordinal
            if (result.stage == SteepStage.TENG_BO) boilingCount += 1
            if (result.stage == SteepStage.CHU_FEI || result.stage == SteepStage.XIE_YAN) {
                waitingCount += 1
            }
            lastValidStage?.let { prev ->
                if (prev != result.stage) {
                    val key = "${prev.name}->${result.stage.name}"
                    transitionCounts[key] = (transitionCounts[key] ?: 0) + 1
                }
            }
            lastValidStage = result.stage
            lastStage = result.stage
        } else {
            invalidCount += 1
        }
    }

    /** 批量记录：与逐条 record 口径一致，省去调用方循环。 */
    fun recordBatch(results: List<StageResult>) {
        for (result in results) record(result)
    }

    /** 合法条目的平均水温；无合法记录返回 0.0，不返 null、不抛除零异常。 */
    fun averageTemp(): Double = if (okCount == 0) 0.0 else tempSum / okCount

    /** 某一阶出现次数；未出现返回 0。 */
    fun countOf(stage: SteepStage): Int = stageCounts[stage] ?: 0

    /** 某动作出现次数；未出现返回 0。 */
    fun countOfAction(action: StageAction): Int = actionCounts[action] ?: 0

    /** 某条相邻推进出现次数；未出现返回 0。 */
    fun countOfTransition(prev: SteepStage, next: SteepStage): Int =
        transitionCounts["${prev.name}->${next.name}"] ?: 0

    /** 出现过的阶数（去重）；用于判断这批汤覆盖了几候。 */
    fun distinctStageCount(): Int = stageCounts.size

    /** 水温跨度：最高减最低；无合法记录为 0.0。 */
    fun tempSpread(): Double = if (okCount == 0) 0.0 else hottest - coldest

    /** 平均阶序序号（0–4）；无合法记录为 0.0，数值越大候汤越接近滚浪。 */
    fun averageOrdinal(): Double = if (okCount == 0) 0.0 else ordinalSum.toDouble() / okCount

    /** 仍在候汤占合法条目比例；无合法记录为 0.0。 */
    fun waitingRatio(): Double = if (okCount == 0) 0.0 else waitingCount.toDouble() / okCount

    /** 到顶阶占合法条目比例；无合法记录为 0.0。 */
    fun boilingRatio(): Double = if (okCount == 0) 0.0 else boilingCount.toDouble() / okCount

    /** 出现次数最多的阶；并列时按阶序取较早一阶；无记录返回 CHU_FEI 占位。 */
    fun mostFrequentStage(): SteepStage {
        if (stageCounts.isEmpty()) return SteepStage.CHU_FEI
        return stageCounts.entries.maxWith(compareBy({ it.value }, { StageBounds.ordinalOf(it.key) })).key
    }

    /** 合法占比：0.0–1.0；空记录为 0.0。 */
    fun validRatio(): Double = if (eventTotal == 0) 0.0 else okCount.toDouble() / eventTotal

    /** 是否有过任何判定记录。 */
    fun hasRecords(): Boolean = eventTotal > 0

    /** 重置全部累计：开新一批候汤分析前调用，避免跨批污染阶分布与均值。 */
    fun reset() {
        eventTotal = 0
        okCount = 0
        invalidCount = 0
        tempSum = 0.0
        hottest = 0.0
        coldest = 0.0
        stageCounts.clear()
        actionCounts.clear()
        transitionCounts.clear()
        boilingCount = 0
        waitingCount = 0
        ordinalSum = 0
        lastValidStage = null
        lastStage = SteepStage.CHU_FEI
    }
}
