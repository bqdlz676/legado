package io.legado.app.core.host.meshweavestep

import kotlin.math.PI
import kotlin.math.max

/** 编目分阶宿主：校验→落阶→用工折算，无状态、不抛异常。 */
class MeshWeaveHost {

    private val spec = MeshWeaveSpec

    /** 校验入参：先排 NaN/无穷，再查目数与直径区间，首个非法项落码返回。 */
    fun validate(input: MeshWeaveInput): MeshWeaveErr {
        if (!input.isFinite()) return MeshWeaveErr.NAN_OR_INFINITE
        if (input.meshPerInch < spec.MESH_MIN) return MeshWeaveErr.MESH_TOO_SMALL
        if (input.meshPerInch > spec.MESH_MAX) return MeshWeaveErr.MESH_TOO_LARGE
        if (input.diameterMm < spec.DIAMETER_MIN_MM || input.diameterMm > spec.DIAMETER_MAX_MM) {
            return MeshWeaveErr.DIAMETER_INVALID
        }
        return MeshWeaveErr.OK
    }

    /** 落阶主判定：按五道工序顺序匹配，首道命中即返回；边界值归低阶。 */
    fun stageOf(meshPerInch: Double): MeshWeaveStage? {
        if (!meshPerInch.isFinite() || meshPerInch <= 0.0) return null
        return MeshWeaveStage.values().firstOrNull { it.contains(meshPerInch) }
    }

    /** 边界命中标记：目数等于四道边界之一即为边界批次，供归属复核。 */
    fun onBoundary(meshPerInch: Double): Boolean {
        if (!meshPerInch.isFinite()) return false
        return meshPerInch == spec.BOUNDARY_1 ||
            meshPerInch == spec.BOUNDARY_2 ||
            meshPerInch == spec.BOUNDARY_3 ||
            meshPerInch == spec.BOUNDARY_4
    }

    /** 工序区间：返回当前工序的上下界；非法目数回落全零区间。 */
    fun stageRange(stage: MeshWeaveStage?): Pair<Double, Double> {
        if (stage == null) return 0.0 to 0.0
        return stage.lowerExclusive to stage.upperInclusive
    }

    /** 下一道工序：末道之后返回 null，不做循环回绕。 */
    fun nextStage(stage: MeshWeaveStage?): MeshWeaveStage? {
        if (stage == null) return null
        return MeshWeaveStage.values().firstOrNull { it.order == stage.order + 1 }
    }

    /** 上一道工序：首道之前返回 null，保证工序链单向可溯。 */
    fun prevStage(stage: MeshWeaveStage?): MeshWeaveStage? {
        if (stage == null) return null
        return MeshWeaveStage.values().firstOrNull { it.order == stage.order - 1 }
    }

    /** 用工折算：筛面面积乘目数难度系数；直径非法时回落零工时。 */
    fun laborMinutes(mesh: Double, diameterMm: Double): Double {
        if (!mesh.isFinite() || mesh <= 0.0) return 0.0
        if (!diameterMm.isFinite() || diameterMm <= 0.0) return 0.0
        val area = PI * (diameterMm / 2.0) * (diameterMm / 2.0)
        val areaFactor = area / 10000.0
        val meshFactor = 1.0 + mesh / 60.0
        return 18.0 * areaFactor * meshFactor
    }

    /** 主入口：校验通过后落阶；非法入参返回空工序结果，不抛异常。 */
    fun compute(input: MeshWeaveInput): MeshWeaveResult {
        val err = validate(input)
        if (err != MeshWeaveErr.OK) {
            return MeshWeaveResult(input, err, null, 0.0, 0.0, false, 0.0)
        }
        val stage = stageOf(input.meshPerInch)
        if (stage == null) {
            return MeshWeaveResult(input, MeshWeaveErr.MESH_TOO_SMALL, null, 0.0, 0.0, false, 0.0)
        }
        val (lower, upper) = stageRange(stage)
        val labor = laborMinutes(input.meshPerInch, input.diameterMm)
        return MeshWeaveResult(
            input,
            MeshWeaveErr.OK,
            stage,
            lower,
            upper,
            onBoundary(input.meshPerInch),
            labor
        )
    }

    /** 批量口径：逐条 compute，宿主无状态，重复调用结果一致（幂等）。 */
    fun computeAll(inputs: List<MeshWeaveInput>): List<MeshWeaveResult> =
        inputs.map { compute(it) }

    /** 工序链完整性：给定一组结果，检查 1→5 五道是否各至少出现一次。 */
    fun chainComplete(results: List<MeshWeaveResult>): Boolean {
        val orders = results.mapNotNull { it.stage?.order }.toSet()
        return MeshWeaveStage.values().all { orders.contains(it.order) }
    }

    /** 工序顺序缺口：返回缺失的工序顺序号，供排产补单。 */
    fun missingStages(results: List<MeshWeaveResult>): List<Int> {
        val orders = results.mapNotNull { it.stage?.order }.toSet()
        return MeshWeaveStage.values().filter { !orders.contains(it.order) }.map { it.order }
    }

    /** 相邻工序跨度：两道工序顺序差；非法工序回落零跨度。 */
    fun stageGap(a: MeshWeaveStage?, b: MeshWeaveStage?): Int {
        if (a == null || b == null) return 0
        return max(0, b.order - a.order)
    }

    /** 目数密度标签：粗/中/细/特细，与工序落阶互为参照，不改变落阶归属。 */
    fun densityLabel(mesh: Double): String {
        if (!mesh.isFinite() || mesh <= 0.0) return "未知"
        return when {
            mesh <= spec.BOUNDARY_1 -> "粗筛"
            mesh <= spec.BOUNDARY_2 -> "中筛"
            mesh <= spec.BOUNDARY_3 -> "细筛"
            else -> "特细筛"
        }
    }

    /** 工序可达性：下一道或同阶允许流转，跨阶与回退返回 false。 */
    fun canAdvance(from: MeshWeaveStage?, to: MeshWeaveStage?): Boolean {
        if (from == null || to == null) return false
        return to.order == from.order || to.order == from.order + 1
    }

    /** 流转标签：相邻/同阶/跳阶/回退，供排产日志标注工序衔接状态。 */
    fun transitionTag(from: MeshWeaveStage?, to: MeshWeaveStage?): String {
        if (from == null || to == null) return "未知"
        return when {
            to.order == from.order -> "同阶"
            to.order == from.order + 1 -> "相邻"
            to.order > from.order + 1 -> "跳阶"
            else -> "回退"
        }
    }

    /** 链式累计用工：按结果列表逐条累加有效批次用工，非法批次不计入。 */
    fun chainLaborMinutes(results: List<MeshWeaveResult>): Double =
        results.filter { it.isValid }.sumOf { it.laborMinutes }

    /** 工序标准用工占比：五道工序在整条链上的工时分配口径，供排产参考。 */
    fun stageLaborShare(stage: MeshWeaveStage): Double {
        val weights = mapOf(
            MeshWeaveStage.POMA to 0.2,
            MeshWeaveStage.QIDI to 0.2,
            MeshWeaveStage.BIANMU to 0.3,
            MeshWeaveStage.SHANGKUANG to 0.15,
            MeshWeaveStage.XIUBIAN to 0.15
        )
        return weights[stage] ?: 0.0
    }
}
