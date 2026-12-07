package io.legado.app.core.host.tallowblank

/**
 * 空态兜底聚合：累计条数、修复率、各 case 分布。
 * 为什么可变状态只放在 Stats：Host 无状态可重入，空态分布单独收口，便于回放对账。
 */
class TallowBlankStats {

    private var total: Int = 0
    private var recovered: Int = 0
    private val caseTally: MutableMap<BlankCase, Int> = mutableMapOf()

    /** 记录一条兜底快照；无论修复与否都计入总数，case 按标签归类。 */
    fun record(model: TallowBlankModel) {
        total += 1
        if (model.recovered) recovered += 1
        caseTally[model.caseTag] = (caseTally[model.caseTag] ?: 0) + 1
    }

    /** 指定 case 累计条数：供测试按六种空态分别断言占比。 */
    fun caseCount(caseTag: BlankCase): Int = caseTally[caseTag] ?: 0

    /** 修复条目总数：= recovered，供修复率断言复用。 */
    fun recoveredCount(): Int = recovered

    /** 正常态条目数：未被兜底修复的条目，反映输入干净程度。 */
    fun cleanCount(): Int = total - recovered

    /** 异常修复态条目数：被兜底的非正常条目，与 recovered 同源。 */
    fun recoveredCases(): Int = recovered

    /** 干净率：= 1 - 修复率，供输入干净程度展示，空聚合返回 0。 */
    fun cleanRate(): Double = if (total == 0) 0.0 else cleanCount().toDouble() / total

    /** 出现过的 case 标签清单：供空态分布文案消费，不暴露内部 Map。 */
    fun caseLabels(): List<String> = caseTally.keys.map { it.tag }

    /** 聚合是否为空：初始态判读，供空态测试与懒加载判断。 */
    fun isEmpty(): Boolean = total == 0

    /** 是否存在被兜底修复的条目：recovered 大于 0 即有空态被收口。 */
    fun hasRecovered(): Boolean = recovered > 0

    /** 快照：导出只读数据类；空聚合时修复率为 0、分布空表。 */
    fun snapshot(): Snapshot = Snapshot(
        total = total,
        recovered = recovered,
        recoveryRate = if (total == 0) 0.0 else recovered.toDouble() / total,
        perCase = caseTally.toMap()
    )

    /** 聚合快照：case 分布用 Map 拷贝，外部改不回内部表。 */
    data class Snapshot(
        val total: Int,
        val recovered: Int,
        val recoveryRate: Double,
        val perCase: Map<BlankCase, Int>
    ) {
        companion object {
            /** 空聚合：供初始态与测试占位，计数全零、分布空表，不抛空指针。 */
            val Empty: Snapshot = Snapshot(
                total = 0,
                recovered = 0,
                recoveryRate = 0.0,
                perCase = emptyMap()
            )
        }
    }
}
