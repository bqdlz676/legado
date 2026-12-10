package io.legado.app.core.host.carriageboxblank

/**
 * 空态统计注记：类别、旗标条数、清洗后量级摘要。
 * 摘要只做可读拼接，不参与任何判定；判定始终回到 BlankResult 字段。
 */
data class CarriageBoxBlankStats(
    val kind: BlankKind,
    val flagCount: Int,
    val summary: String
) {

    /** 类别中文短名透传。 */
    fun kindLabel(): String {
        return kind.label
    }

    /** 是否属于六种坏输入之一：OK 以外皆为兜底态。 */
    fun isDegraded(): Boolean {
        return kind != BlankKind.OK
    }

    /** 旗标清单的可读拼接：空清单返回“无旗标”。 */
    fun flagsText(flags: List<String>): String {
        if (flags.isEmpty()) return "无旗标"
        return flags.joinToString("、")
    }

    /** 量级档位：极巨 / 极微 / 常规三档，供注记配色取用。 */
    fun magnitudeBand(diameter: Double): String {
        return when {
            diameter > BlankDefaults.HUGE_LIMIT -> "极巨"
            diameter > 0.0 && diameter < BlankDefaults.TINY_FLOOR -> "极微"
            else -> "常规"
        }
    }

    /** 是否带量级越界类别：极巨与极微单独成档，区别于装配缺失类。 */
    fun isMagnitudeIssue(): Boolean {
        return kind == BlankKind.HUGE || kind == BlankKind.TINY
    }

    /** 是否带装配缺失类别：空车轮、零轮径、负轴长属于装不上的问题。 */
    fun isAssemblyIssue(): Boolean {
        return kind == BlankKind.EMPTY_WHEELS
            || kind == BlankKind.ZERO_DIAMETER
            || kind == BlankKind.NEG_AXLE
    }

    /** 旗标是否为空的反向判断：供上层决定是否显示“已校正”角标。 */
    fun hasNoFlag(): Boolean {
        return flagCount == 0
    }

    /** 类别排序键：正常态最前，其余按枚举顺序，供兜底清单稳定排列。 */
    fun rankKey(): Int {
        return kind.ordinal
    }

    /** 快照：类别、旗标条数、摘要成 Map 透出，数值本体留在结果对象内。 */
    fun snapshot(): Map<String, Any> {
        return mapOf(
            "kind" to kind.name,
            "flagCount" to flagCount,
            "summary" to summary
        )
    }

    companion object {
        /** 空态兜底注记：正常类别、零旗标、空摘要，缺数据时直接取用。 */
        val Empty = CarriageBoxBlankStats(BlankKind.OK, 0, "")
    }
}
