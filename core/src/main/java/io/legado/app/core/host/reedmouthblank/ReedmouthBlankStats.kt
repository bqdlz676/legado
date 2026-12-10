package io.legado.app.core.host.reedmouthblank

/**
 * 兜底批次汇总：按七态清点件数，分开可恢复与不可恢复件，并按处置等级分栏。
 * 为什么单独汇总：兜底链路要回答"这批料有多少能用、多少要退回重量"，
 * 单条状态表达不了比例。
 */
data class ReedmouthBlankSummary(
    val total: Int,
    val recoveredCount: Int,
    val unrecoveredCount: Int,
    val reworkCount: Int,
    val rejectCount: Int,
    val byStatus: Map<ReedmouthBlankStatus, Int>,
    val byRepairLevel: Map<ReedmouthRepairLevel, Int>
)

/**
 * 兜底汇总宿主：纯计数，不改写单条结果。
 * 空列表返回全零台账，空态下前端仍可铺空表。
 */
class ReedmouthBlankStats {

    /** 汇总入口：逐条累加状态与处置等级计数，并按 recovered 标志分两栏。 */
    fun summarize(results: List<ReedmouthBlankResult>): ReedmouthBlankSummary {
        val total = results.size
        var recoveredCount = 0
        var unrecoveredCount = 0
        var reworkCount = 0
        var rejectCount = 0
        // 七态台账预置全态，缺态记 0，取键不必判空。
        val byStatus = linkedMapOf<ReedmouthBlankStatus, Int>()
        for (status in ReedmouthBlankStatus.entries) {
            byStatus[status] = 0
        }
        val byRepairLevel = linkedMapOf<ReedmouthRepairLevel, Int>()
        for (level in ReedmouthRepairLevel.entries) {
            byRepairLevel[level] = 0
        }

        for (item in results) {
            byStatus[item.status] = (byStatus[item.status] ?: 0) + 1
            byRepairLevel[item.repairLevel] = (byRepairLevel[item.repairLevel] ?: 0) + 1
            if (item.recovered) {
                recoveredCount += 1
            } else {
                unrecoveredCount += 1
            }
            when (item.repairLevel) {
                ReedmouthRepairLevel.REPAIR, ReedmouthRepairLevel.RECHECK -> reworkCount += 1
                ReedmouthRepairLevel.REJECT_BLANK -> rejectCount += 1
                ReedmouthRepairLevel.NONE -> Unit
            }
        }

        return ReedmouthBlankSummary(
            total = total,
            recoveredCount = recoveredCount,
            unrecoveredCount = unrecoveredCount,
            reworkCount = reworkCount,
            rejectCount = rejectCount,
            byStatus = byStatus,
            byRepairLevel = byRepairLevel
        )
    }

    /** 不可恢复件清单口径：退回重量 / 补料的逐条对象。 */
    fun unrecovered(results: List<ReedmouthBlankResult>): List<ReedmouthBlankResult> {
        return results.filter { !it.recovered }
    }

    /** 退回重量清单：处置等级为 REJECT_BLANK 的件，供退料台账逐条复核。 */
    fun rejects(results: List<ReedmouthBlankResult>): List<ReedmouthBlankResult> {
        return results.filter { it.repairLevel == ReedmouthRepairLevel.REJECT_BLANK }
    }

    /** 六类兜底工厂标签清单：供批量自检逐态跑一遍，防止某一态漏测。 */
    fun blankCaseLabels(): List<String> {
        return ReedmouthBlankStatus.entries
            .filter { it != ReedmouthBlankStatus.OK }
            .map { it.label }
    }

    /** 待跟进件数：复测与夹取可修件合计，供工序派单排队。 */
    fun followUpCount(results: List<ReedmouthBlankResult>): Int {
        return results.count {
            it.repairLevel == ReedmouthRepairLevel.RECHECK ||
                it.repairLevel == ReedmouthRepairLevel.REPAIR
        }
    }
}
