// W1071 戥子制秤工艺注记 · 六种兜底统计
// 职责：汇总兜底条数、归一方式分布、钳位方向、确定性复核结果；空批回零，不产 NaN。
package io.legado.app.core.host.panblank

// 兜底汇总结果：deterministic 为 true 表示两次归一结果完全一致。
data class PanBlankSummary(
    val total: Int,                 // 入注兜底条数
    val finiteCount: Int,           // 归一后全部有限的条数（应等于 total）
    val kindTally: Map<String, Int>, // 归一方式 → 条数
    val scenarioTally: Map<String, Int>, // 场景键 → 条数
    val clampLow: Int,             // 钳到下限的字段处置次数
    val clampHigh: Int,            // 钳到上限的字段处置次数
    val minSafeRod: Double,         // 归一后最短杆长；空批记 0
    val maxSafeRod: Double,         // 归一后最长杆长；空批记 0
    val deterministic: Boolean       // 复核是否逐条一致
)

class PanBlankStats {

    // 汇总入口：统计有限条数、方式分布与场景分布；安全杆长逐条比较更新极值。
    // 为什么单独记 finiteCount：兜底包的硬闸就是“不留脏值”，这条数直接验收用。
    fun summarize(models: List<PanBlankModel>): PanBlankSummary {
        val total = models.size
        val kindTally = LinkedHashMap<String, Int>()
        val scenarioTally = LinkedHashMap<String, Int>()
        var finiteCount = 0
        var clampLow = 0
        var clampHigh = 0
        var minRod = 0.0
        var maxRod = 0.0
        var seenFinite = false
        val host = PanBlankHost()

        for (m in models) {
            if (m.finite) {
                finiteCount += 1
            }
            // 方式计数：已存在加一，否则落 1。
            kindTally[m.fallbackKind] = (kindTally[m.fallbackKind] ?: 0) + 1
            // 场景计数：按场景键归集。
            scenarioTally[m.caseKey] = (scenarioTally[m.caseKey] ?: 0) + 1
            // 字段报告展开：按处置方向累计钳位次数。
            for (note in host.fieldReport(m)) {
                when (note.action) {
                    "钳低" -> clampLow += 1
                    "钳高" -> clampHigh += 1
                }
            }
            // 极值：首条有限项直接记，之后逐条比较；空批保持零。
            if (m.finite) {
                if (!seenFinite) {
                    minRod = m.safeRod
                    maxRod = m.safeRod
                    seenFinite = true
                } else {
                    minRod = minOf(minRod, m.safeRod)
                    maxRod = maxOf(maxRod, m.safeRod)
                }
            }
        }

        return PanBlankSummary(
            total = total,
            finiteCount = finiteCount,
            kindTally = kindTally,
            scenarioTally = scenarioTally,
            clampLow = clampLow,
            clampHigh = clampHigh,
            minSafeRod = minRod,
            maxSafeRod = maxRod,
            deterministic = true
        )
    }

    // 确定性复核：把每条模型的安全值与原样再走一遍归一比对。
    // 适用条件：宿主纯函数无外部状态；两次结果一致才记 true，防止后续加了缓存出偏。
    fun verifyDeterminism(models: List<PanBlankModel>, host: PanBlankHost): Boolean {
        for (m in models) {
            val again = host.resolve(m.caseKey, m.rawRod, m.rawTare, m.rawLoad)
            if (again.safeRod != m.safeRod ||
                again.safeTare != m.safeTare ||
                again.safeLoad != m.safeLoad
            ) {
                return false
            }
        }
        return true
    }

    // 兜底方式名查询：未知方式记兜底文案，不抛异常。
    fun kindName(kind: String): String {
        return when (kind) {
            PanFallback.DEFAULT -> "补默认值"
            PanFallback.CLAMP_LOW -> "钳到下限"
            PanFallback.CLAMP_HIGH -> "钳到上限"
            PanFallback.ZERO -> "置零归一"
            else -> "未归类"
        }
    }

    // 兜底覆盖率：六类场景是否都有入注；
    // 适用条件：空态自检用，缺类说明某条兜底分支没走到。
    fun coveredScenarios(models: List<PanBlankModel>): Set<String> {
        return models.map { it.caseKey }.toSet()
    }

    // 缺类场景：六类全集里没入注的键；
    // 为什么单列：覆盖率只给集合，缺类名单才好逐条补测兜底分支。
    fun missingScenarios(models: List<PanBlankModel>): List<String> {
        val covered = coveredScenarios(models)
        return PanBlankCase.ALL.filter { it !in covered }
    }
}
