package io.legado.app.core.sky

import io.legado.app.core.chronicle.GuaStripPlannerContract

/**
 * FU-238 节气盘 / 卦条几何纯计算（纯 JVM 纯函数；不联网、不读时钟、不渲染、不引平台包）。
 *
 * ## 干什么 / 为什么
 *
 * 只产出两套几何数值：① 节气盘 24 个刻度点的周向角度；② 十二消息卦条 12 段的起止角。
 * 绘制（圆弧、刻字、热区、色值、动效）一律归表现层另单，本件不出任何视图对象。
 *
 * ## 角度口径（与切片-27 §六.4「上端夏至、下端冬至、中横线二分」对齐）
 *
 * - 零点：冬至刻度 = 0°；沿**逆时针**方向每节点递增 [Contract.POINT_STEP_DEG]（15°），
 *   周天 360°；夏至在对面 180°。
 * - 卦条 12 段：每段 [Contract.GUA_SEGMENT_DEG]（30°），复卦自 0°（冬至）起，逆时针
 *   排到坤卦收尾 360°；段为半开区间 [startDeg, endDeg)。
 * - 角度为纯几何坐标，不含纬度相位、不做吸附；吸附 / 连续推进规则归 JieqiSolver 与
 *   GuaStripPlanner，本件不混用。
 *
 * ## 边界
 *
 * 卦名 / 节气名查表未命中落 [GeometryResult.Invalidated]，不就近取最近刻度、不落默认段；
 * 角度恒为有限值，输出前归一到 [0, 360)。
 */
interface SolarDialGeometryContract2 {

    /**
     * 节气盘点位条目（不可变）。
     * @param index 点位序位 0..23；0 = 冬至，逆时针递增。
     * @param termName 节气名。
     * @param angleDeg 周向角度（度，[0, 360)）；0° = 冬至。
     */
    data class DialPoint(
        val index: Int,
        val termName: String,
        val angleDeg: Double,
    )

    /**
     * 卦条分段条目（不可变）。
     * @param index 卦段序位 0..11；0 = 复卦，逆时针递增。
     * @param guaName 消息卦名。
     * @param startDeg 段起始角（度，含）。
     * @param endDeg 段结束角（度，不含；末段收尾 360°）。
     */
    data class GuaSegment(
        val index: Int,
        val guaName: String,
        val startDeg: Double,
        val endDeg: Double,
    )

    /** 两态封闭结论：查表解得 / 失效，互斥，禁 null 兜底。 */
    sealed interface GeometryResult {

        /** 解得点位角度。 */
        data class PointResolved(val point: DialPoint) : GeometryResult

        /** 解得卦段起止角。 */
        data class SegmentResolved(val segment: GuaSegment) : GeometryResult

        /** 查表未命中：名称不在二十四节气 / 十二辟卦表内；不就近猜测。 */
        data class Invalidated(val reason: String) : GeometryResult
    }

    /** 判定规则与常量表集中处（纯函数，阈值 / 系数单一来源，供单测逐例核对）。 */
    object Contract {

        /** 节气盘刻度总数：二十四节气。 */
        const val TERM_COUNT: Int = 24

        /** 相邻刻度周向间隔（度）：周天 360° / 24。 */
        const val POINT_STEP_DEG: Double = 15.0

        /** 卦段总数：十二辟卦。 */
        const val GUA_COUNT: Int = 12

        /** 每卦段周向跨度（度）：周天 360° / 12。 */
        const val GUA_SEGMENT_DEG: Double = 30.0

        /**
         * 节气序位（0 = 冬至，逆时针）；名序与 [JieqiSolverContract] 24 名同源，
         * 只重排几何起点，不另造节气名表。
         */
        private val TERM_ORDER: List<String> = listOf(
            "冬至", "小寒", "大寒", "立春", "雨水", "惊蛰",
            "春分", "清明", "谷雨", "立夏", "小满", "芒种",
            "夏至", "小暑", "大暑", "立秋", "处暑", "白露",
            "秋分", "寒露", "霜降", "立冬", "小雪", "大雪",
        )

        /** 二十四点位全表：序位 × 步长即角度；同输入恒同输出。 */
        fun dialPoints(): List<DialPoint> = TERM_ORDER.mapIndexed { index, name ->
            DialPoint(
                index = index,
                termName = name,
                angleDeg = index * POINT_STEP_DEG,
            )
        }

        /** 十二卦段全表：卦名复用 [GuaStripPlannerContract.Contract.ORDER]，不另抄辟卦序。 */
        fun guaSegments(): List<GuaSegment> =
            GuaStripPlannerContract.Contract.ORDER.mapIndexed { index, gua ->
                val start = index * GUA_SEGMENT_DEG
                GuaSegment(
                    index = index,
                    guaName = gua.label,
                    startDeg = start,
                    endDeg = start + GUA_SEGMENT_DEG,
                )
            }

        /** 按节气名查点位角度；未命中落 [GeometryResult.Invalidated]。 */
        fun pointAngleOf(termName: String): GeometryResult {
            val index = TERM_ORDER.indexOf(termName)
            if (index < 0) {
                return GeometryResult.Invalidated(
                    "节气名「$termName」不在二十四节气表内，不就近取最近刻度",
                )
            }
            return GeometryResult.PointResolved(dialPoints()[index])
        }

        /** 按卦名查卦段起止角；未命中落 [GeometryResult.Invalidated]。 */
        fun segmentOf(guaName: String): GeometryResult {
            val segments = guaSegments()
            val index = segments.indexOfFirst { it.guaName == guaName }
            if (index < 0) {
                return GeometryResult.Invalidated(
                    "卦名「$guaName」不在十二辟卦表内，不就近取相邻卦段",
                )
            }
            return GeometryResult.SegmentResolved(segments[index])
        }
    }
}

/**
 * FU-238 几何纯函数门面（归功能侧）：规则收口在 [SolarDialGeometryContract2.Contract]，
 * 本对象只做门面转发。
 */
object SolarDialGeometry2 : SolarDialGeometryContract2 {

    /** 点位全表门面：委托 [SolarDialGeometryContract2.Contract.dialPoints]。 */
    fun dialPoints(): List<SolarDialGeometryContract2.DialPoint> =
        SolarDialGeometryContract2.Contract.dialPoints()

    /** 卦段全表门面：委托 [SolarDialGeometryContract2.Contract.guaSegments]。 */
    fun guaSegments(): List<SolarDialGeometryContract2.GuaSegment> =
        SolarDialGeometryContract2.Contract.guaSegments()

    /** 点位查表门面：委托 [SolarDialGeometryContract2.Contract.pointAngleOf]。 */
    fun pointAngleOf(termName: String): SolarDialGeometryContract2.GeometryResult =
        SolarDialGeometryContract2.Contract.pointAngleOf(termName)

    /** 卦段查表门面：委托 [SolarDialGeometryContract2.Contract.segmentOf]。 */
    fun segmentOf(guaName: String): SolarDialGeometryContract2.GeometryResult =
        SolarDialGeometryContract2.Contract.segmentOf(guaName)
}
