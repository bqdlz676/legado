package io.legado.app.core.a2.luojing2

import kotlin.math.abs
import kotlin.math.min

/**
 * 二十四山定位表。
 *
 * 角度口径（全仓统一）：正北为 0°，顺时针为正，归一范围 [0,360)。
 *
 * 为什么按顺时针排：罗经盘面自子位起顺时针布山，与地图方位角同向；若改逆时针，
 * 山名索引与上层军图标绘会整体镜像，两套口径无法对账，故表序固定为顺时针。
 */
object MountTable {

    /** 二十四山：八天干 + 十二地支 + 四维，顺时针自正北子位起。 */
    val MOUNTS: List<String> = listOf(
        "子", "癸", "丑", "艮", "寅", "甲", "卯", "乙", "辰", "巽", "巳", "丙",
        "午", "丁", "未", "坤", "申", "庚", "酉", "辛", "戌", "乾", "亥", "壬",
    )

    /** 山数；外露常量避免各层各写魔数。 */
    const val MOUNT_COUNT: Int = 24

    /** 每山所占角度；360 / 24 = 15。 */
    const val MOUNT_SPAN: Double = 15.0

    /** 交界线容差：距两山交界线 0.1° 以内即判 boundary。 */
    const val BOUNDARY_TOLERANCE: Double = 0.1
}

/**
 * 一条落山结果。
 *
 * @param mountain 命中山名
 * @param index 山序（0 子 … 23 壬），顺时针
 * @param wrapped 输入角度越界（负或 ≥360），已包回 [0,360)
 * @param boundary 落在两山交界线容差内；按约定取前山（顺时针前一山）
 * @param angle 归一后的角度 [0,360)
 */
data class MountHit(
    val mountain: String,
    val index: Int,
    val wrapped: Boolean,
    val boundary: Boolean,
    val angle: Double,
)

/**
 * 二十四山定位器：把方位角落到某一山。
 *
 * 为什么交界取前山：交界瞬间两侧等距，归前归后必须全仓一致；约定归顺时针前一山，
 * 与扇区「边界计入后一扇」互为对照——罗经山向以先到者为据，扇区以进位者为据，
 * 两处口径在统计件里分别计数，不互相挪用。
 */
object MountLocator {

    /** 把角度包回 [0,360)；负角与超圈角先补圈再取模。 */
    private fun wrap360(deg: Double): Double = ((deg % 360.0) + 360.0) % 360.0

    /** 两角度沿圆周的最短弧长（0..180），用于判交界距离。 */
    private fun circularDistance(a: Double, b: Double): Double {
        val d = abs(a - b)
        return min(d, 360.0 - d)
    }

    /** 定位入口：返回落山结果，越界角度先归一。 */
    fun locate(angleDeg: Double): MountHit {
        val wrapped = angleDeg < 0.0 || angleDeg >= 360.0
        val angle = wrap360(angleDeg)

        val boundaryIndex = nearestBoundary(angle)
        val boundary = boundaryIndex >= 0

        var index = ((angle + MountTable.MOUNT_SPAN / 2.0) / MountTable.MOUNT_SPAN).toInt()
        index = ((index % MountTable.MOUNT_COUNT) + MountTable.MOUNT_COUNT) % MountTable.MOUNT_COUNT
        if (boundary) {
            // 交界线归前山：边界线位于前山与后山之间，取顺时针前一山。
            index = (index - 1 + MountTable.MOUNT_COUNT) % MountTable.MOUNT_COUNT
        }

        return MountHit(
            mountain = MountTable.MOUNTS[index],
            index = index,
            wrapped = wrapped,
            boundary = boundary,
            angle = angle,
        )
    }

    /**
     * 找最近交界线：交界线位于两山正中，即 7.5° + k·15°。
     * 返回交界线前一山的索引；无交界命中返回 -1。
     */
    private fun nearestBoundary(angle: Double): Int {
        for (k in 0 until MountTable.MOUNT_COUNT) {
            val boundary = MountTable.MOUNT_SPAN / 2.0 + k * MountTable.MOUNT_SPAN
            // 比较带 1e-9 浮点容差：恰在 0.1° 边界上的角度不被浮点误差推出容差窗。
            if (circularDistance(angle, boundary) <= MountTable.BOUNDARY_TOLERANCE + 1e-9) {
                return k
            }
        }
        return -1
    }
}
