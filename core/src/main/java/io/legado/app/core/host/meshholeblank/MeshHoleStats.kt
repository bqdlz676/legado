package io.legado.app.core.host.meshholeblank

import kotlin.math.abs

/** 六种兜底统计宿主：归类计数、修补介入汇总、兜底覆盖率与幂等复核。 */
class MeshHoleStats {

    /** 汇总载体：六类计数、修补字段总数、兜底介入率与规范化均值。 */
    data class Summary(
        val total: Int,
        val patched: Int,
        val normal: Int,
        val kindDistribution: Map<MeshHoleKind, Int>,
        val patchFieldCount: Int,
        val avgPatchedPerResult: Double,
        val avgNormalizedDiameter: Double,
        val avgNormalizedMesh: Double
    )

    /** 汇总主入口：空批次返回全零汇总，不抛异常、不返回 null。 */
    fun summarize(results: List<MeshHoleResult>): Summary {
        val patched = results.count { it.isPatched }
        val normal = results.size - patched
        val kinds = results.groupingBy { it.kind }.eachCount()
        val patchFields = results.sumOf { it.patches.patchedCount }
        val patchAvg = if (results.isEmpty()) 0.0 else patchFields.toDouble() / results.size
        val diameterAvg = avg(results.map { it.normalizedDiameterMm })
        val meshAvg = avg(results.map { it.normalizedMesh })
        return Summary(
            results.size,
            patched,
            normal,
            kinds,
            patchFields,
            patchAvg,
            diameterAvg,
            meshAvg
        )
    }

    /** 兜底介入率：非 NORMAL 批次占比；空批次回落零值。 */
    fun patchRate(results: List<MeshHoleResult>): Double {
        if (results.isEmpty()) return 0.0
        return results.count { it.isPatched }.toDouble() / results.size
    }

    /** 单类计数：按归类枚举返回条数，未出现的类记零。 */
    fun kindCounts(results: List<MeshHoleResult>): Map<MeshHoleKind, Int> {
        val counts = MeshHoleKind.values().associateWith { 0 }.toMutableMap()
        results.forEach { r -> counts[r.kind] = (counts[r.kind] ?: 0) + 1 }
        return counts
    }

    /** 字段修补分布：分别统计直径/深度/目数被兜底替换的次数。 */
    fun patchFieldBreakdown(results: List<MeshHoleResult>): Map<String, Int> {
        val diameter = results.count { it.patches.diameterPatched }
        val depth = results.count { it.patches.depthPatched }
        val mesh = results.count { it.patches.meshPatched }
        return mapOf("diameter" to diameter, "depth" to depth, "mesh" to mesh)
    }

    /** 规范化自检：所有输出值必须落在工艺区间内，兜底不得引入新越界。 */
    fun normalizedInRange(results: List<MeshHoleResult>): Boolean {
        val spec = MeshHoleSpec
        return results.all { r ->
            r.normalizedDiameterMm in spec.DIAMETER_MIN_MM..spec.DIAMETER_MAX_MM &&
                r.normalizedDepthMm in spec.DEPTH_MIN_MM..spec.DEPTH_MAX_MM &&
                r.normalizedMesh in spec.MESH_MIN..spec.MESH_MAX
        }
    }

    /** 非空自检：兜底结果对象与规范化字段永不为 null，字段值有限。 */
    fun noNullFinite(results: List<MeshHoleResult>): Boolean {
        return results.all { r ->
            r.normalizedDiameterMm.isFinite() &&
                r.normalizedDepthMm.isFinite() &&
                r.normalizedMesh.isFinite()
        }
    }

    /** 幂等复核：同一入参连走两次兜底，归类与规范化值逐条等值。 */
    fun isIdempotent(host: MeshHoleHost, inputs: List<MeshHoleInput>): Boolean {
        val first = host.resolveAll(inputs)
        val second = host.resolveAll(inputs)
        if (first.size != second.size) return false
        return first.zip(second).all { (x, y) ->
            x.kind == y.kind &&
                abs(x.normalizedDiameterMm - y.normalizedDiameterMm) <= 1e-9 &&
                abs(x.normalizedDepthMm - y.normalizedDepthMm) <= 1e-9 &&
                abs(x.normalizedMesh - y.normalizedMesh) <= 1e-9 &&
                x.patches == y.patches
        }
    }

    /** 单类占比：指定兜底情形占总数比例，空批次回落零。 */
    fun kindRate(results: List<MeshHoleResult>, kind: MeshHoleKind): Double {
        if (results.isEmpty()) return 0.0
        return results.count { it.kind == kind }.toDouble() / results.size
    }

    /** 修补最多的兜底情形：按修补字段总数排序，并列时取枚举序靠前的一类。 */
    fun mostPatchedKind(results: List<MeshHoleResult>): MeshHoleKind? {
        if (results.isEmpty()) return null
        return results.groupBy { it.kind }
            .mapValues { entry -> entry.value.sumOf { it.patches.patchedCount } }
            .maxByOrNull { it.value }?.key
    }

    /** 规范化目数分档：粗/中/细，阈值与形制口径对齐，只作标注。 */
    fun meshBand(mesh: Double): String {
        if (!mesh.isFinite()) return "未知"
        return when {
            mesh < 12.0 -> "粗"
            mesh < 40.0 -> "中"
            else -> "细"
        }
    }

    /** 规范化目数分档分布：统计兜底后筛面落在哪一档。 */
    fun normalizedMeshBands(results: List<MeshHoleResult>): Map<String, Int> {
        return results.groupingBy { meshBand(it.normalizedMesh) }.eachCount()
    }

    /** 确定性自检：六类工厂结果的规范化值必须与兜底常量快照一致。 */
    fun deterministicAgainstSnapshot(
        results: List<MeshHoleResult>,
        snapshot: Triple<Double, Double, Double>
    ): Boolean {
        val (d, dep, m) = snapshot
        return results.all { r ->
            (!r.patches.diameterPatched || r.normalizedDiameterMm == d) &&
                (!r.patches.depthPatched || r.normalizedDepthMm == dep) &&
                (!r.patches.meshPatched || r.normalizedMesh == m)
        }
    }

    /** 均值工具：空列表回落零值，杜绝除零。 */
    private fun avg(values: List<Double>): Double {
        if (values.isEmpty()) return 0.0
        return values.sum() / values.size
    }
}
