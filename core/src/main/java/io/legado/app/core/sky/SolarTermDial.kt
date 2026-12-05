package io.legado.app.core.sky

/**
 * FU-238 节气盘与卦条几何纯计算（纯 JVM，零平台依赖；无 I/O、无随机、无可变全局）。
 *
 * 〔口径冻结〕
 * - 盘面 24 节点：冬至锚定 0°，沿**逆时针**每 15° 一节点；角度一律规范到 [0, 360)。
 * - 0° 与 360° 是同一位置，禁止重复出点：最后一节点落在 345°，不补 360°。
 * - 卦条 12 段：每段 30°，自 0° 起按 复→临→泰→大壮→夬→乾→姤→遁→否→观→剥→坤 排；
 *   段为半开弧 [startDeg, startDeg + sweepDeg)，末段收尾于 360°（边界值不另出节点）。
 * - 本件只给几何角度，不做节气时刻历算（历算归 [YueLing]）。
 */
object SolarTermDial {

    /** 相邻节气节点角距：15°（360 / 24）。 */
    private const val STEP_DEG: Float = 15f

    /** 卦段弧宽：30°（360 / 12）。 */
    private const val ARC_DEG: Float = 30f

    /** 盘面临界角：0° 与 360° 同位，出点只保留 0°。 */
    private const val FULL_DEG: Float = 360f

    /** 自冬至起逆时针排列的二十四节气名（与 0°、15°、…、345° 一一对应）。 */
    private val DIAL_TERMS: List<String> = listOf(
        "冬至", "小寒", "大寒", "立春", "雨水", "惊蛰",
        "春分", "清明", "谷雨", "立夏", "小满", "芒种",
        "夏至", "小暑", "大暑", "立秋", "处暑", "白露",
        "秋分", "寒露", "霜降", "立冬", "小雪", "大雪",
    )

    /** 自 0° 起逆时针排列的十二消息卦名（与 12 段弧一一对应）。 */
    private val ARC_HEXAGRAMS: List<String> = listOf(
        "复", "临", "泰", "大壮", "夬", "乾",
        "姤", "遁", "否", "观", "剥", "坤",
    )

    /**
     * 二十四节气盘节点。
     * @return 24 个 [DialNode]，首点冬至 0°，逆时针 15° 步进；角度全部 ∈ [0, 360)，无 360 重复点。
     */
    fun dial(): List<DialNode> =
        DIAL_TERMS.mapIndexed { index, term ->
            DialNode(term, normalize(index * STEP_DEG))
        }

    /**
     * 十二消息卦弧条。
     * @return 12 个 [HexagramArc]，每段宽 30°；首尾相接无缝无叠，末段收尾于 360°。
     */
    fun hexagramArcs(): List<HexagramArc> =
        ARC_HEXAGRAMS.mapIndexed { index, hexagram ->
            HexagramArc(
                hexagram = hexagram,
                startDeg = normalize(index * ARC_DEG),
                sweepDeg = ARC_DEG,
            )
        }

    /** 角度规范到 [0, 360)：支持负角与超圈回绕；360.0 归一为 0.0。 */
    private fun normalize(deg: Float): Float {
        val wrapped = deg % FULL_DEG
        return if (wrapped < 0f) wrapped + FULL_DEG else wrapped
    }
}

/**
 * 盘面上的单个节气节点（不可变纯数据）。
 * @param term 节气名。
 * @param angleDeg 盘面角（度，逆时针自冬至 0° 起；∈ [0, 360)）。
 */
data class DialNode(val term: String, val angleDeg: Float)

/**
 * 单条消息卦弧段（不可变纯数据）。
 * @param hexagram 卦名。
 * @param startDeg 弧起点角（度，∈ [0, 360)）。
 * @param sweepDeg 弧扫过角宽（度，固定 30°）。
 */
data class HexagramArc(val hexagram: String, val startDeg: Float, val sweepDeg: Float)
