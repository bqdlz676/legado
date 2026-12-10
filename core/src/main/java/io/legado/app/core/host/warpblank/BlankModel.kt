package io.legado.app.core.host.warpblank

import kotlin.math.abs

/**
 * 兜底输入模型：尺寸与角度允许为 null，用于覆盖空数据场景。
 *
 * 六种待兜输入：空尺寸（null）、零角、负尺寸、全 NaN、极巨、极微。
 * 模型层不做修正，只承载原始录入；归一化与兜底全部在 Host 层完成。
 */
data class BlankModel(
    val lengthMm: Double?,
    val widthMm: Double?,
    val angleDeg: Double?
) {

    /** 归一化后命中的情形枚举，决定兜底策略。 */
    enum class BlankStatus(val label: String) {
        /** 数值正常，无需兜底。 */
        NORMAL("正常"),

        /** 存在 null 字段：空尺寸，按默认值补齐。 */
        EMPTY_DIMENSION("空尺寸"),

        /** 安装角为零：垂直投影无偏摆，属正常边界但单独标记。 */
        ZERO_ANGLE("零角"),

        /** 尺寸为负：钳制到零并标记超差。 */
        NEGATIVE_SIZE("负尺寸"),

        /** 三个数值全为 NaN：整体取默认值。 */
        ALL_NAN("全 NaN"),

        /** 数值极巨：截断到上限，避免下游溢出。 */
        HUGE("极巨"),

        /** 数值极微：抬升到下限，避免除零与浮点退化。 */
        TINY("极微")
    }

    companion object {
        /** 极巨上限：1e12 mm，超过即判定为脏数据式巨值。 */
        const val HUGE_LIMIT: Double = 1.0E12

        /** 极微下限：1e-9 mm，小于此正值视为可忽略的退化量。 */
        const val TINY_LIMIT: Double = 1.0E-9

        /** 巨值截断上限：与极巨上限同值，防止截断后再次越界。 */
        const val CAP_DIM: Double = 1.0E12

        /** 微值抬升下限：与极微下限同值。 */
        const val FLOOR_DIM: Double = 1.0E-9

        /** 默认长度：毫米，空尺寸与全 NaN 时补齐。 */
        const val DEFAULT_LENGTH: Double = 100.0

        /** 默认宽度：毫米。 */
        const val DEFAULT_WIDTH: Double = 40.0

        /** 默认安装角：0°，即顺冲程方向安装。 */
        const val DEFAULT_ANGLE: Double = 0.0

        /** 角度合法范围：±90°，极巨角度在此收敛。 */
        const val ANGLE_LIMIT_DEG: Double = 90.0

        /** 空模型工厂：三项全 null，作为清单缺行的占位。 */
        fun empty(): BlankModel = BlankModel(null, null, null)

        /** 默认样例工厂：合法常规构件，供预览与测试基准。 */
        fun defaultSample(): BlankModel =
            BlankModel(DEFAULT_LENGTH, DEFAULT_WIDTH, DEFAULT_ANGLE)
    }

    /** 是否任一字段为 null：空尺寸守卫的前置判定。 */
    fun anyNull(): Boolean = lengthMm == null || widthMm == null || angleDeg == null

    /** 是否三项全 null：与部分 null 区分，便于统计缺行比例。 */
    fun allNull(): Boolean = lengthMm == null && widthMm == null && angleDeg == null

    /** 非 null 字段中是否含 NaN：全 NaN 守卫的前置判定。 */
    fun anyNaN(): Boolean =
        lengthMm?.let { it.isNaN() } ?: false ||
            widthMm?.let { it.isNaN() } ?: false ||
            angleDeg?.let { it.isNaN() } ?: false

    /** 为 null 的字段个数：供清单统计缺数据面。 */
    fun nullFieldCount(): Int =
        listOf(lengthMm == null, widthMm == null, angleDeg == null).count { it }

    /** 是否存在极巨值：尺寸超上限或角度超 ±90°。 */
    fun hasHugeValue(): Boolean =
        (lengthMm ?: 0.0) > HUGE_LIMIT ||
            (widthMm ?: 0.0) > HUGE_LIMIT ||
            abs(angleDeg ?: 0.0) > ANGLE_LIMIT_DEG

    /** 是否存在极微正值：0 到下限之间的尺寸。 */
    fun hasTinyValue(): Boolean {
        val l = lengthMm
        val w = widthMm
        return (l != null && l > 0.0 && l < TINY_LIMIT) ||
            (w != null && w > 0.0 && w < TINY_LIMIT)
    }

    /** 是否存在负尺寸：长度或宽度为负；角度偏负不算负尺寸。 */
    fun hasNegativeSize(): Boolean = negativeFieldCount() > 0

    /** 安装角是否为零：null 不算零角，由空尺寸分支处理。 */
    fun angleIsZero(): Boolean = angleDeg != null && angleDeg == 0.0

    /** 负尺寸字段个数：长度、宽度分别计数，供定位是哪一维超差。 */
    fun negativeFieldCount(): Int =
        listOf(
            (lengthMm ?: 0.0) < 0.0,
            (widthMm ?: 0.0) < 0.0
        ).count { it }
}
