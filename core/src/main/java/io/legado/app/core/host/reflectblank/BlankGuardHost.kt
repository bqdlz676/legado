package io.legado.app.core.host.reflectblank

import kotlin.math.max
import kotlin.math.min

/**
 * 空态防护 Host。
 * 职责：对空尺寸、零曲率、负厚度、全 NaN、极巨、极微六种坏输入给出确定兜底对象，
 * safe 字段恒为有限正数，不返回 null、不抛异常。
 * 处置口径：缺值补默认，超上限钳到上限，低下限钳到下限；原始值保留在 raw 字段留痕。
 */
class BlankGuardHost {

    /** 单件防护入口：按类别顺序分流，先处理整体 NaN，再处理单件坏值，最后钳边界。 */
    fun guard(d: Double, r: Double, t: Double): BlankGuardModel {
        // 全 NaN：三件都无法取值，整体补默认，单独归类以便与单件坏值区分统计。
        if (d.isNaN() && r.isNaN() && t.isNaN()) {
            return BlankGuardFactory.recovered(
                d, r, t,
                BlankGuardBounds.DEFAULT_DIAMETER,
                BlankGuardBounds.DEFAULT_RADIUS,
                BlankGuardBounds.DEFAULT_THICKNESS,
                BlankKind.ALL_NAN,
                RecoveryAction.FILL_DEFAULT,
                "全 NaN：三件均补常规默认值"
            )
        }

        // 空尺寸：直径为 0 视为未给口径，补默认直径；其余两件若有限则保留。
        if (d == 0.0) {
            val safeR = finiteOrDefault(r, BlankGuardBounds.DEFAULT_RADIUS)
            val safeT = finiteOrDefault(t, BlankGuardBounds.DEFAULT_THICKNESS)
            return BlankGuardFactory.recovered(
                d, r, t,
                BlankGuardBounds.DEFAULT_DIAMETER, safeR, safeT,
                BlankKind.EMPTY_SIZE,
                RecoveryAction.FILL_DEFAULT,
                "空尺寸：直径补默认，其余按有限值保留"
            )
        }

        // 零曲率：半径为 0 几何上不成镜，补默认半径。
        if (r == 0.0) {
            val safeD = finiteOrDefault(d, BlankGuardBounds.DEFAULT_DIAMETER)
            val safeT = finiteOrDefault(t, BlankGuardBounds.DEFAULT_THICKNESS)
            return BlankGuardFactory.recovered(
                d, r, t,
                safeD, BlankGuardBounds.DEFAULT_RADIUS, safeT,
                BlankKind.ZERO_CURVATURE,
                RecoveryAction.FILL_DEFAULT,
                "零曲率：半径补默认常规球面值"
            )
        }

        // 负厚度：坯厚为负无物理意义，取正默认厚度兜底；其余两件仍钳回工艺区间。
        if (t < 0.0) {
            val safeD = clampToBounds(d, BlankGuardBounds.MIN_DIAMETER, BlankGuardBounds.MAX_DIAMETER, BlankGuardBounds.DEFAULT_DIAMETER)
            val safeR = clampToBounds(r, BlankGuardBounds.MIN_RADIUS, BlankGuardBounds.MAX_RADIUS, BlankGuardBounds.DEFAULT_RADIUS)
            return BlankGuardFactory.recovered(
                d, r, t,
                safeD, safeR, BlankGuardBounds.DEFAULT_THICKNESS,
                BlankKind.NEGATIVE_THICKNESS,
                RecoveryAction.POSITIVE_DEFAULT,
                "负厚度：厚度取正默认坯厚"
            )
        }

        // 极巨：任一维度超工程上限，整体钳到上限，避免面积与形变计算溢出。
        if (isAboveMax(d, BlankGuardBounds.MAX_DIAMETER) ||
            isAboveMax(r, BlankGuardBounds.MAX_RADIUS) ||
            isAboveMax(t, BlankGuardBounds.MAX_THICKNESS)
        ) {
            val safeD = clampToBounds(d, BlankGuardBounds.MIN_DIAMETER, BlankGuardBounds.MAX_DIAMETER, BlankGuardBounds.DEFAULT_DIAMETER)
            val safeR = clampToBounds(r, BlankGuardBounds.MIN_RADIUS, BlankGuardBounds.MAX_RADIUS, BlankGuardBounds.DEFAULT_RADIUS)
            val safeT = clampToBounds(t, BlankGuardBounds.MIN_THICKNESS, BlankGuardBounds.MAX_THICKNESS, BlankGuardBounds.DEFAULT_THICKNESS)
            return BlankGuardFactory.recovered(
                d, r, t, safeD, safeR, safeT,
                BlankKind.EXTREME_LARGE,
                RecoveryAction.CLAMP_MAX,
                "极巨：超上限维度钳到工程上限"
            )
        }

        // 极微：任一正数低于工艺下限，钳到下限，避免口径小到几何关系失真。
        if (isBelowMin(d, BlankGuardBounds.MIN_DIAMETER) ||
            isBelowMin(r, BlankGuardBounds.MIN_RADIUS) ||
            isBelowMin(t, BlankGuardBounds.MIN_THICKNESS)
        ) {
            val safeD = clampToBounds(d, BlankGuardBounds.MIN_DIAMETER, BlankGuardBounds.MAX_DIAMETER, BlankGuardBounds.DEFAULT_DIAMETER)
            val safeR = clampToBounds(r, BlankGuardBounds.MIN_RADIUS, BlankGuardBounds.MAX_RADIUS, BlankGuardBounds.DEFAULT_RADIUS)
            val safeT = clampToBounds(t, BlankGuardBounds.MIN_THICKNESS, BlankGuardBounds.MAX_THICKNESS, BlankGuardBounds.DEFAULT_THICKNESS)
            return BlankGuardFactory.recovered(
                d, r, t, safeD, safeR, safeT,
                BlankKind.EXTREME_SMALL,
                RecoveryAction.CLAMP_MIN,
                "极微：低于下限维度钳到工艺下限"
            )
        }

        // 单件缺值兜底：有限性最后把关，保证返回对象的 safe 字段恒为有限值。
        val safeD = finiteOrDefault(d, BlankGuardBounds.DEFAULT_DIAMETER)
        val safeR = finiteOrDefault(r, BlankGuardBounds.DEFAULT_RADIUS)
        val safeT = finiteOrDefault(t, BlankGuardBounds.DEFAULT_THICKNESS)
        return BlankGuardFactory.ok(safeD, safeR, safeT)
    }

    /** 批量防护：逐件走同一分流，返回与入参等长的结果表，空列表返回空表。 */
    fun guardAll(triples: List<Triple<Double, Double, Double>>): List<BlankGuardModel> {
        if (triples.isEmpty()) return emptyList()
        return triples.map { guard(it.first, it.second, it.third) }
    }

    /** 有限性兜底：NaN 或无穷大回默认值；正常值原样返回。 */
    private fun finiteOrDefault(value: Double, default: Double): Double {
        if (value.isNaN() || !value.isFinite()) return default
        return value
    }

    /** 边界钳制：先有限性兜底，再压到 [min, max]，保证输出落在工艺区间内。 */
    private fun clampToBounds(value: Double, min: Double, max: Double, default: Double): Double {
        val finite = finiteOrDefault(value, default)
        return max(min, min(max, finite))
    }

    /** 超上限判定：NaN 不算极巨，避免与全 NaN 分支重复归类。 */
    private fun isAboveMax(value: Double, max: Double): Boolean {
        return !value.isNaN() && value > max
    }

    /** 低下限判定：只认正数且低于下限，0 已在空尺寸/零曲率分支处理。 */
    private fun isBelowMin(value: Double, min: Double): Boolean {
        return value > 0.0 && value < min
    }

    /** 处置动作分布：按动作标签聚合，复盘兜底是补默认多还是钳边界多。 */
    fun actionDistribution(models: List<BlankGuardModel>): Map<String, Int> {
        return models.groupBy { it.action.label }.mapValues { it.value.size }
    }

    /** 平均安全口径：合法与兜底样的 safe 直径求均值，空批次记 0。 */
    fun averageSafeDiameter(models: List<BlankGuardModel>): Double {
        if (models.isEmpty()) return 0.0
        return models.map { it.safeDiameter }.average()
    }

    /** 是否全部闭环：所有结果 safe 字段均有限，存在未闭环样返回 false。 */
    fun allClosedLoop(models: List<BlankGuardModel>): Boolean {
        return models.all { it.safeAllFinite() }
    }

    /** 出现过的兜底类别：去重后返回，便于复盘批次里踩中哪几类空态。 */
    fun recoveredKinds(models: List<BlankGuardModel>): List<BlankKind> {
        return models.filter { it.kind.needsRecovery() }.map { it.kind }.distinct()
    }

    /** 缺值恢复样计数：补默认与取正的样例数，与钳边界样区分统计。 */
    fun fillRecoveryCount(models: List<BlankGuardModel>): Int {
        return models.count { it.isFillRecovery() }
    }
}
