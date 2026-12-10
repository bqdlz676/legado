package io.legado.app.core.host.kiteframeform

/**
 * 形制推算结果的汇总统计。
 *
 * 统计口径：只汇总 [FormResult]，不重新推算；空批与全非法批都给出确定的零值，
 * 不抛异常、不返回 null。平均值在有效条数为零时回 0，避免除零。
 */
data class FormStats(
    val total: Int,
    val valid: Int,
    val invalid: Int,
    val totalWindArea: Double,
    val avgWindArea: Double,
    val maxWindArea: Double,
    val totalPaperArea: Double,
    val totalLineLength: Double
) {
    companion object {
        /** 空批零值：所有计数为 0、所有金额类字段为 0，作为兜底默认。 */
        fun empty(): FormStats = FormStats(
            total = 0,
            valid = 0,
            invalid = 0,
            totalWindArea = 0.0,
            avgWindArea = 0.0,
            maxWindArea = 0.0,
            totalPaperArea = 0.0,
            totalLineLength = 0.0
        )
    }
}

/**
 * 形制汇总执行层。
 * 为什么单独成类：Host 负责逐条推算，Stats 负责跨条聚合，
 * 两类职责拆开后，单测可以分别覆盖推算口径与汇总口径，互不牵连。
 */
class FormStatsHost {

    /**
     * 汇总一批形制结果。
     * 遍历一次同时累加有效条数、受风面积、用纸面积与提线长度，
     * 避免多次扫表；最大值在同一次遍历里更新。
     */
    fun summarize(results: List<FormResult>): FormStats {
        if (results.isEmpty()) return FormStats.empty()

        var valid = 0
        var totalWind = 0.0
        var totalPaper = 0.0
        var totalLine = 0.0
        var maxWind = 0.0

        for (r in results) {
            if (r.ok) {
                valid += 1
                totalWind += r.windArea
                totalPaper += r.paperArea
                totalLine += r.lineLengthM
                if (r.windArea > maxWind) maxWind = r.windArea
            }
        }

        val invalid = results.size - valid
        val avgWind = if (valid > 0) totalWind / valid else 0.0
        return FormStats(
            total = results.size,
            valid = valid,
            invalid = invalid,
            totalWindArea = totalWind,
            avgWindArea = avgWind,
            maxWindArea = maxWind,
            totalPaperArea = totalPaper,
            totalLineLength = totalLine
        )
    }

    /** 有效条数：ok 为 true 的结果数量。 */
    fun validCount(results: List<FormResult>): Int {
        return results.count { it.ok }
    }

    /** 非法条数：ok 为 false 的结果数量。 */
    fun invalidCount(results: List<FormResult>): Int {
        return results.count { !it.ok }
    }

    /** 受风面积合计；非法条的面积字段本就是 0，直接求和口径一致。 */
    fun totalWindArea(results: List<FormResult>): Double {
        return results.sumOf { it.windArea }
    }

    /** 用纸面积合计。 */
    fun totalPaperArea(results: List<FormResult>): Double {
        return results.sumOf { it.paperArea }
    }

    /** 提线长度合计，供整批备料参考。 */
    fun totalLineLength(results: List<FormResult>): Double {
        return results.sumOf { it.lineLengthM }
    }

    /** 最大受风面积；空批回 0。 */
    fun maxWindArea(results: List<FormResult>): Double {
        if (results.isEmpty()) return 0.0
        return results.maxOf { it.windArea }
    }

    /**
     * 平均受风面积；有效条数为 0 时回 0，杜绝除零。
     * 为什么按有效条平均而不是全部条：非法条没有可信面积，摊进分母会拉低均值、误导备料。
     */
    fun avgWindArea(results: List<FormResult>): Double {
        val valid = results.filter { it.ok }
        if (valid.isEmpty()) return 0.0
        return valid.sumOf { it.windArea } / valid.size
    }

    /** 按错误码分组计数，便于排查一批骨架里哪类不合格最多。 */
    fun countByCode(results: List<FormResult>): Map<Int, Int> {
        val map = HashMap<Int, Int>()
        for (r in results) {
            map[r.code] = (map[r.code] ?: 0) + 1
        }
        return map
    }

    /** 取出受风面积最大的一条；空批返回 null 由调用方兜底。 */
    fun topWindArea(results: List<FormResult>): FormResult? {
        if (results.isEmpty()) return null
        return results.maxByOrNull { it.windArea }
    }

    /** 合格率：有效条占全部条的比例（0–1）；空批回 0。 */
    fun passRate(results: List<FormResult>): Double {
        if (results.isEmpty()) return 0.0
        return validCount(results).toDouble() / results.size
    }

    /** 最小受风面积；空批回 0。供排查薄翼面骨架。 */
    fun minWindArea(results: List<FormResult>): Double {
        if (results.isEmpty()) return 0.0
        return results.minOf { it.windArea }
    }

    /** 用纸面积与受风面积的比值均值；无有效条回 1.08 基准。 */
    fun paperToWindRatio(results: List<FormResult>): Double {
        val valid = results.filter { it.ok && it.windArea > 0.0 }
        if (valid.isEmpty()) return 1.08
        val totalPaper = valid.sumOf { it.paperArea }
        val totalWind = valid.sumOf { it.windArea }
        if (totalWind <= 0.0) return 1.08
        return totalPaper / totalWind
    }

    /** 需纸总张数：把用纸面积换算成标准熟宣张数，向上取整。 */
    fun paperSheetsTotal(results: List<FormResult>): Int {
        val host = FormHost()
        return results.sumOf { host.paperSheetsNeeded(it.paperArea) }
    }

    /** 按错误码取人读说明；未知码回“未知错误”。 */
    fun messageOf(code: Int): String {
        return when (code) {
            FORM_CODE_OK -> "正常"
            FORM_CODE_WINGSPAN -> "翼展越界"
            FORM_CODE_RIB -> "骨数非法"
            FORM_CODE_ANGLE -> "迎风角越界"
            FORM_CODE_NAN -> "含 NaN"
            else -> "未知错误"
        }
    }
}
