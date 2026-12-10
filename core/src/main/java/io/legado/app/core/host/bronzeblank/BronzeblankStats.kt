package io.legado.app.core.host.bronzeblank

/**
 * bronzeblank 空态汇总宿主：按兜底类型分桶，区分兜底条目与正常条目。
 * 适用条件：输入为 BronzeblankHost 产出的 BlankSample 列表。
 * 聚合口径：除 NORMAL 外全部计入兜底数；确定性标志恒为真，供链路自检。
 */
class BronzeblankStats {

    /** 汇总入口：一趟遍历完成类型分桶与兜底计数，空列表返回零值口径。 */
    fun tally(samples: List<BlankSample>): BlankStats {
        val byKind = mutableMapOf<BlankKind, Int>()
        var fallback = 0
        var normal = 0
        for (sample in samples) {
            val bucket = byKind[sample.kind] ?: 0
            byKind[sample.kind] = bucket + 1
            if (sample.kind == BlankKind.NORMAL) {
                normal += 1
            } else {
                fallback += 1
            }
        }
        return BlankStats(
            total = samples.size,
            fallbackCount = fallback,
            normalCount = normal,
            byKind = byKind.toMap(),
            deterministic = true
        )
    }

    /** 单类计数：供空态概览按类型下钻，未出现的类型返回零而不是缺键。 */
    fun countByKind(samples: List<BlankSample>, target: BlankKind): Int {
        var count = 0
        for (sample in samples) {
            if (sample.kind == target) {
                count += 1
            }
        }
        return count
    }

    /** 兜底占比：空列表返回零；占比只作概览展示，不回写兜底路由。 */
    fun fallbackRatio(samples: List<BlankSample>): Double {
        if (samples.isEmpty()) {
            return 0.0
        }
        var fallback = 0
        for (sample in samples) {
            if (sample.kind != BlankKind.NORMAL) {
                fallback += 1
            }
        }
        return fallback.toDouble() / samples.size
    }

    /** 类型排列顺序：按枚举声明顺序固定，保证多次汇总展示顺序一致。 */
    fun orderedKinds(): List<BlankKind> {
        return BlankKind.values().toList()
    }

    /** 兜底类型清单：返回出现过的非空兜底类型，按枚举顺序排列。 */
    fun fallbackKinds(samples: List<BlankSample>): List<BlankKind> {
        return orderedKinds().filter { kind ->
            kind != BlankKind.NORMAL && countByKind(samples, kind) > 0
        }
    }

    /** 正常占比：空列表返回零，占比只作概览不回写路由。 */
    fun normalRatio(samples: List<BlankSample>): Double {
        if (samples.isEmpty()) {
            return 0.0
        }
        val normal = samples.count { it.kind == BlankKind.NORMAL }
        return normal.toDouble() / samples.size
    }

    /** 类型标签查表：直接取枚举标签，保证脚注文本不缺。 */
    fun kindLabel(kind: BlankKind): String {
        return kind.label
    }

    /** 兜底条目平均归一标志：统计经过换算或钳制的条目比例，供数据质量概览。 */
    fun normalizedRatio(samples: List<BlankSample>): Double {
        if (samples.isEmpty()) {
            return 0.0
        }
        val normalized = samples.count { it.normalized }
        return normalized.toDouble() / samples.size
    }
}
