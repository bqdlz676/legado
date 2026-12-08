package io.legado.app.core.host.socketblank

/**
 * 兜底情形批量汇总。
 *
 * 为什么单独统计兜底恢复率：入口脏数据占比能反映上游录入质量；
 * 缺省一致性检查用来发现“某类兜底忘了回落标准尺寸”的回归。
 */
data class BlankStats(
    /** 输入对象总数。 */
    val total: Int,
    /** 触发兜底的对象数。 */
    val recoveredCount: Int,
    /** 正常未兜底对象数。 */
    val normalCount: Int,
    /** 按情形枚举计数，六类兜底加 NORMAL 各占一键。 */
    val byKind: Map<BlankKind, Int>,
    /** 兜底恢复率：兜底数 / 总数；总数为零时为 0.0。 */
    val recoveryRate: Double,
    /** 正常率：正常件 / 总数；总数为零时为 0.0。 */
    val normalRatio: Double,
    /** 本次出现过的坏输入情形；正常件不计入。 */
    val badKindsPresent: List<BlankKind>,
    /** 坏情形中文标签列表，与 badKindsPresent 同序；供报告直接展示。 */
    val badKindLabels: List<String>,
    /** 出现过的坏情形种数；无坏输入时为 0。 */
    val badKindCount: Int,
    /** 本批是否出现过任一坏输入；空批为 false。 */
    val hasBadInput: Boolean,
    /** 所有兜底对象是否都回落标准缺省尺寸；无兜底对象时为 true。 */
    val defaultsConsistent: Boolean
)

/**
 * 兜底汇总器。
 * 适用条件：对一批 BlankFallback 做入口质量注记；空列表返回全零确定对象。
 */
class SocketblankStats {

    /**
     * 汇总一组兜底对象。
     * 按枚举计数；恢复率 = 兜底条数 / 总条数；缺省一致性逐条比对标准缺省值。
     */
    fun summarize(items: List<BlankFallback>): BlankStats {
        val recovered = items.filter { it.recovered }
        val normal = items.filter { !it.recovered }

        val byKind = LinkedHashMap<BlankKind, Int>()
        for (kind in BlankKind.values()) {
            byKind[kind] = 0
        }
        for (item in items) {
            byKind[item.kind] = (byKind[item.kind] ?: 0) + 1
        }

        var rate = 0.0
        var normalRatio = 0.0
        if (items.isNotEmpty()) {
            rate = recovered.size.toDouble() / items.size
            normalRatio = normal.size.toDouble() / items.size
        }

        // 出现过的坏情形：去重后按枚举顺序列出，便于报告标注上游短板。
        val badKinds = BlankKind.values().filter { kind ->
            kind != BlankKind.NORMAL && (byKind[kind] ?: 0) > 0
        }

        // 一致性：兜底对象的三项尺寸必须全部等于标准缺省值；任一不符即判不一致。
        var consistent = true
        for (item in recovered) {
            if (item.baseD != BlankDefault.BASE ||
                item.shaftH != BlankDefault.SHAFT ||
                item.socketD != BlankDefault.SOCKET
            ) {
                consistent = false
            }
        }

        val labels = badKinds.map { it.label }

        return BlankStats(
            total = items.size,
            recoveredCount = recovered.size,
            normalCount = normal.size,
            byKind = byKind,
            recoveryRate = rate,
            normalRatio = normalRatio,
            badKindsPresent = badKinds,
            badKindLabels = labels,
            badKindCount = badKinds.size,
            hasBadInput = badKinds.isNotEmpty(),
            defaultsConsistent = consistent
        )
    }
}
