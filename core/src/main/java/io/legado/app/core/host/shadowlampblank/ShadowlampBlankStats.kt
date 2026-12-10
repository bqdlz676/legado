package io.legado.app.core.host.shadowlampblank

// 空态汇总：统计一批解析结果中各病态档的数量、兜底占比与确定性指纹。
// 指纹用于回归对照：同批兜底结果重算应得到同一指纹和。

/** 汇总结果契约。kindCounts 以 BlankKind.fallbackKinds 顺序对齐。 */
data class ShadowlampBlankStats(
    val total: Int,
    val normalCount: Int,
    val fallbackCount: Int,
    val kindCounts: Map<String, Int>,
    val kindRatios: Map<String, Double>,
    val dominantKind: String,
    val fingerprint: Double
) {
    /** 兜底占比：录入页据此判断空态输入是否集中在某一类病态。 */
    val fallbackRatio: Double
        get() = if (total <= 0) 0.0 else fallbackCount.toDouble() / total

    /** 取指定类别数量：未出现过的类别返回零。 */
    fun countOf(kind: String): Int = kindCounts[kind] ?: 0
}

/** 汇总计算器。无状态纯函数。 */
class ShadowlampBlankStatsCalculator {

    /** 主汇总入口。空清单返回全零兜底；
     *  适用条件：传入列表为 ShadowlampBlankHost.resolve 的结果。 */
    fun summarize(results: List<BlankOut>): ShadowlampBlankStats {
        if (results.isEmpty()) {
            return emptyStats()
        }

        var normal = 0
        var fallback = 0
        var fingerprint = 0.0
        val kindCounts = HashMap<String, Int>()
        for (kind in BlankKind.fallbackKinds) {
            kindCounts[kind] = 0
        }

        for (result in results) {
            // 指纹由输出字段求和构成；兜底值固定，因此同类别指纹贡献恒定。
            fingerprint += result.height + result.width + result.eyeSpacing +
                result.freedom.toDouble() + result.rodRatio
            if (result.isNormal) {
                normal += 1
            } else {
                fallback += 1
                kindCounts[result.kind] = (kindCounts[result.kind] ?: 0) + 1
            }
        }

        // 各类占比以总样本为分母；主导类别取计数最高者，并列取清单靠前的类别。
        val kindRatios = HashMap<String, Double>()
        for (kind in BlankKind.fallbackKinds) {
            kindRatios[kind] = if (results.isEmpty()) 0.0 else (kindCounts[kind] ?: 0).toDouble() / results.size
        }
        val dominantKind = dominantKind(kindCounts)
        return ShadowlampBlankStats(
            total = results.size,
            normalCount = normal,
            fallbackCount = fallback,
            kindCounts = kindCounts,
            kindRatios = kindRatios,
            dominantKind = dominantKind,
            fingerprint = fingerprint
        )
    }

    /** 主导类别计算：计数最高者优先；并列取清单靠前类别，保证结果确定。 */
    private fun dominantKind(kindCounts: Map<String, Int>): String {
        var best = ""
        var bestCount = -1
        for (kind in BlankKind.fallbackKinds) {
            val count = kindCounts[kind] ?: 0
            if (count > bestCount) {
                bestCount = count
                best = kind
            }
        }
        return best
    }

    /** 空清单兜底：计数全零，指纹记零。 */
    private fun emptyStats(): ShadowlampBlankStats {
        val kindCounts = HashMap<String, Int>()
        val kindRatios = HashMap<String, Double>()
        for (kind in BlankKind.fallbackKinds) {
            kindCounts[kind] = 0
            kindRatios[kind] = 0.0
        }
        return ShadowlampBlankStats(
            total = 0,
            normalCount = 0,
            fallbackCount = 0,
            kindCounts = kindCounts,
            kindRatios = kindRatios,
            dominantKind = "",
            fingerprint = 0.0
        )
    }
}
