package io.legado.app.core.chronicle

import kotlin.math.floor
import kotlin.math.isFinite

/**
 * 国学层「十二消息卦条连续推进与高亮过渡」刻度内核（纯 JVM 纯函数；不联网、不读时钟、
 * 不读文件、不引平台包、不渲染）。
 *
 * ## 职责（切片-27 冲突 14 / §7.3.2 / C-16）
 *
 * 消息卦条是「读相位」的刻度件：随直射点纬度连续推进，**不吸附、不跳卦**，当令卦高亮
 * 随相位在线性过渡带内连续过渡；与「松手吸附最近节气刻度」的节气盘是两件控件，不混用
 * 一套吸附规则。本件只出条位置、主 / 次卦位与高亮权重、过渡带标记与失效态结论；
 * 绘制、动效曲线、色值一律归表现层另单。
 *
 * ## 与既有内核分工（只读调用、互不回写）
 *
 * - 对 [GanzhiCosmoContract]：彼件按公历月日离散查表得卦气名与爻位；本件按直射点纬度
 *   连续求刻度位置与相邻卦权重，不复算干支、不查公历区间。卦名与爻位口径与彼件对齐
 *   （六爻自下而上，true 阳爻 / false 阴爻）。
 * - 对上层状态派生：本件不持有太阳向量、不读系统时钟；直射点纬度由上游注入，同输入
 *   同输出，幂等可复算。
 *
 * ## 口径与边界
 *
 * - 卦序固定：复 → 临 → 泰 → 大壮 → 夬 → 乾 → 姤 → 遁 → 否 → 观 → 剥 → 坤
 *   （切片-27 C-09 / T3）。
 * - 直射点纬度夹取到 ±23.44° 回归线内并留痕（[Resolved.clamped]），不抛异常、不就近
 *   改判卦位；非国学模式直接落 [InvalidationReason.NOT_GUOXUE] 失效态，对应冲突 13
 *   零残留判据：切回地图模式卦条全部摘除。
 * - 越界 / 非有限 / 几何不可用一律落 sealed 失效分支带回中文理由，禁 `null` 兜底、
 *   禁静默择一。权重和恒为 1（线性过渡），过渡带宽可指定；带宽 ≤0 为硬切，带宽 >1
 *   夹取到 1 个卦位宽并留痕。
 */
interface GuaStripPlannerContract {

    /**
     * 十二消息卦（辟卦）枚举：卦名单字 + 六爻自下而上 + 阳爻数。
     * 序位即卦气消长序：复阳生一阳 → 乾六阳 → 消至坤六阴；表内序禁在他处另抄副本。
     */
    enum class GuaKind(
        val label: String,
        val yaoStatus: List<Boolean>,
        val yangCount: Int,
    ) {
        /** 复：一阳生于下（冬至–大寒前）。 */
        FU("复", listOf(true, false, false, false, false, false), 1),

        /** 临：二阳长（大寒–立春前）。 */
        LIN("临", listOf(true, true, false, false, false, false), 2),

        /** 泰：三阳开泰（立春–惊蛰前）。 */
        TAI("泰", listOf(true, true, true, false, false, false), 3),

        /** 大壮：四阳（惊蛰–清明前）。 */
        DA_ZHUANG("大壮", listOf(true, true, true, true, false, false), 4),

        /** 夬：五阳决一阴（清明–立夏前）。 */
        GUAI("夬", listOf(true, true, true, true, true, false), 5),

        /** 乾：六阳纯乾（夏至前后，北回归线端）。 */
        QIAN("乾", listOf(true, true, true, true, true, true), 6),

        /** 姤：一阴生于下（芒种–小暑前）。 */
        GOU("姤", listOf(false, true, true, true, true, true), 5),

        /** 遁：二阴长（小暑–立秋前）。 */
        DUN("遁", listOf(false, false, true, true, true, true), 4),

        /** 否：三阴（立秋–白露前）。 */
        PI("否", listOf(false, false, false, true, true, true), 3),

        /** 观：四阴（白露–寒露前）。 */
        GUAN("观", listOf(false, false, false, false, true, true), 2),

        /** 剥：五阴剥一阳（寒露–立冬前）。 */
        BO("剥", listOf(false, false, false, false, false, true), 1),

        /** 坤：六阴纯坤（立冬–冬至前）。 */
        KUN("坤", listOf(false, false, false, false, false, false), 0),
        ;
    }

    /**
     * 失效态三档，互斥，禁 null 兜底。
     * [NOT_GUOXUE] 对应冲突 13 零残留：非国学模式卦条不出任何卦位与权重。
     */
    enum class InvalidationReason(val label: String) {
        /** 非国学模式：卦条随道相摘除，零残留。 */
        NOT_GUOXUE("非国学模式：卦条零残留摘除"),

        /** 条长 / 内边距几何不可用：无法换算条位置。 */
        INVALID_GEOMETRY("条长或内边距几何不可用"),

        /** 入参缺失或非有限值：纬度 / 带宽不可受理。 */
        INVALID_INPUT("入参缺失或非有限值"),
    }

    /**
     * 卦位条目（不可变）：序位、卦枚举、爻位快照与阳爻数。
     * @param index 卦序位 0..11，[GuaKind] 固定序内下标。
     * @param gua 卦枚举。
     * @param yaoStatus 六爻自下而上，true 阳爻 / false 阴爻。
     * @param yangCount 阳爻数 0..6。
     */
    data class GuaSlot(
        val index: Int,
        val gua: GuaKind,
        val yaoStatus: List<Boolean>,
        val yangCount: Int,
    )

    /**
     * 卦条规划结论：解得 / 失效，互斥。失效分支不携带任何卦位与权重，供上层整体摘除。
     */
    sealed interface GuaStripResult {

        /**
         * 解得：连续刻度位置 + 主 / 次卦位与线性权重 + 过渡带标记 + 夹取留痕。
         *
         * @param stripPosition 条位置归一化 0..1：0 为冬至端（复），1 为夏至端（乾）；
         *   与槽位几何无关，纯相位坐标。
         * @param trackOffset 条上物理偏移（条长单位）= 内边距 + 位置 × 内轨长；几何
         *   不可用时本结论不会出现。
         * @param main 当令主卦位。
         * @param secondary 相邻次卦位（过渡带左侧为前一卦、右侧为后一卦；核心区为后一卦）。
         * @param mainWeight 主卦高亮权重 0..1。
         * @param secondaryWeight 次卦高亮权重 0..1；与 [mainWeight] 和恒为 1。
         * @param transitioning 是否落在主 / 次卦过渡带内。
         * @param clamped 直射点纬度是否被夹取到 ±23.44° 内并留痕。
         * @param bandWidth 实际生效过渡带宽（卦位宽，已夹取到 0..1）。
         * @param note 留痕注记一句；无附加口径时为空串。
         */
        data class Resolved(
            val stripPosition: Double,
            val trackOffset: Double,
            val main: GuaSlot,
            val secondary: GuaSlot,
            val mainWeight: Double,
            val secondaryWeight: Double,
            val transitioning: Boolean,
            val clamped: Boolean,
            val bandWidth: Double,
            val note: String,
        ) : GuaStripResult

        /** 不可受理：[reason] 档位 + 中文理由；不出默认卦位、不就近猜测。 */
        data class Invalidated(
            val reason: InvalidationReason,
            val detail: String,
        ) : GuaStripResult
    }

    /** 判定规则与常量表集中处（纯函数，阈值 / 系数单一来源，供单测逐例核对）。 */
    object Contract {

        /** 回归线纬度（度）：直射点夹取边界；口径切片-27 §4.6 `declinationDeg` 公式 23.44°。 */
        const val TROPIC_DEG: Double = 23.44

        /** 消息卦总数：十二辟卦。 */
        const val GUA_COUNT: Int = 12

        /** 升段卦位数：纬度代理只覆盖冬至 → 夏至升段六卦（复…乾）；降段六卦待上游年相方向注入。 */
        const val RISING_COUNT: Int = 6

        /** 默认过渡带宽（卦位宽）：规格未给数值，兜底半卦位宽，核心区主卦独占高亮。 */
        const val DEFAULT_BAND: Double = 0.5

        /** 权重和容差：单测按 1e-6 核对；内核运算不裁剪权重。 */
        const val WEIGHT_TOLERANCE: Double = 1e-6

        /** 十二卦固定序；禁在他处另抄一份顺序副本。 */
        val ORDER: List<GuaKind> = listOf(
            GuaKind.FU, GuaKind.LIN, GuaKind.TAI,
            GuaKind.DA_ZHUANG, GuaKind.GUAI, GuaKind.QIAN,
            GuaKind.GOU, GuaKind.DUN, GuaKind.PI,
            GuaKind.GUAN, GuaKind.BO, GuaKind.KUN,
        )

        /**
         * 规划入口：直射点纬度 + 国学模式 + 条几何 → 卦条刻度结论。纯函数，不抛运行时异常。
         *
         * @param latitudeDeg 当前直射点纬度（度）；合法域约 −23.44…+23.44，越界夹取留痕。
         * @param guoxueMode 是否国学模式；false 落 [InvalidationReason.NOT_GUOXUE] 零残留。
         * @param stripLength 卦条条长（条长单位）；≤0 落几何失效。
         * @param padding 条两端内边距（同条长单位）；<0 或内轨长 ≤0 落几何失效。
         * @param transitionBand 过渡带宽（卦位宽）；0 硬切，>1 夹取到 1，非有限值落入参失效。
         * @param weightsEnabled 是否计算主次卦过渡权重；false 时主卦独占权重、不标过渡带。
         */
        fun plan(
            latitudeDeg: Double,
            guoxueMode: Boolean,
            stripLength: Double,
            padding: Double,
            transitionBand: Double = DEFAULT_BAND,
            weightsEnabled: Boolean = true,
        ): GuaStripResult {
            // 闸门①：非国学模式零残留（冲突 13）——不出任何卦位 / 权重。
            if (!guoxueMode) {
                return GuaStripResult.Invalidated(
                    InvalidationReason.NOT_GUOXUE,
                    "非国学模式：卦条随道相摘除，直射点 / 卦条 / 锚点零残留",
                )
            }

            // 闸门②：纬度非有限值（NaN / 无穷）不可受理，不就近取 0。
            if (!latitudeDeg.isFinite()) {
                return GuaStripResult.Invalidated(
                    InvalidationReason.INVALID_INPUT,
                    "直射点纬度非有限值：$latitudeDeg，无法落刻度",
                )
            }

            // 闸门③：条几何不可用——条长 / 内边距非有限、条长 ≤0、内边距为负或内轨长 ≤0。
            val geometryValid = stripLength.isFinite() && padding.isFinite() &&
                stripLength > 0.0 && padding >= 0.0 &&
                stripLength - 2.0 * padding > 0.0
            if (!geometryValid) {
                return GuaStripResult.Invalidated(
                    InvalidationReason.INVALID_GEOMETRY,
                    "条长 $stripLength、内边距 $padding 不可用：内轨长须大于 0",
                )
            }

            // 闸门④：过渡带宽非有限值落入参失效；越界先夹取再留痕。
            if (!transitionBand.isFinite()) {
                return GuaStripResult.Invalidated(
                    InvalidationReason.INVALID_INPUT,
                    "过渡带宽非有限值：$transitionBand",
                )
            }
            val band = transitionBand.coerceIn(0.0, 1.0)
            val notes = mutableListOf<String>()
            if (transitionBand > 1.0 || transitionBand < 0.0) {
                notes += "过渡带宽越界，已夹取到 0..1 个卦位宽"
            }

            // 纬度夹取到回归线内：越界留痕，但不改判卦位、不抛异常。
            val clampedLat = latitudeDeg.coerceIn(-TROPIC_DEG, TROPIC_DEG)
            val clamped = latitudeDeg > TROPIC_DEG + WEIGHT_TOLERANCE ||
                latitudeDeg < -TROPIC_DEG - WEIGHT_TOLERANCE
            if (clamped) {
                notes += "直射点纬度越界，已夹取到 ±${TROPIC_DEG}° 回归线内并留痕"
            }

            // 相位坐标 p：冬至端 0 → 夏至端 1（与切片 §4.6 yinYangPhase 0..1 同轴向）。
            val phase = ((clampedLat + TROPIC_DEG) / (2.0 * TROPIC_DEG)).coerceIn(0.0, 1.0)

            // 升段六卦刻度坐标；端点压到最后一卦位内，避免端点翻卦。
            val cycle = (phase * RISING_COUNT).coerceIn(0.0, RISING_COUNT - 1.0e-12)
            val index = floor(cycle).toInt().coerceIn(0, RISING_COUNT - 1)
            val local = cycle - index

            val leftIndex = (index + GUA_COUNT - 1) % GUA_COUNT
            val rightIndex = (index + 1) % GUA_COUNT

            val resolvedWeights = resolveWeights(
                local = local,
                band = band,
                weightsEnabled = weightsEnabled,
                leftIndex = leftIndex,
                rightIndex = rightIndex,
            )

            val innerLength = stripLength - 2.0 * padding
            val trackOffset = padding + phase * innerLength

            return GuaStripResult.Resolved(
                stripPosition = phase,
                trackOffset = trackOffset,
                main = slotAt(index),
                secondary = slotAt(resolvedWeights.secondaryIndex),
                mainWeight = resolvedWeights.mainWeight,
                secondaryWeight = resolvedWeights.secondaryWeight,
                transitioning = resolvedWeights.transitioning,
                clamped = clamped,
                bandWidth = band,
                note = notes.joinToString("；"),
            )
        }

        /** 卦位条目装配：序位与枚举 / 爻位 / 阳爻数同源，禁手抄第二份。 */
        private fun slotAt(index: Int): GuaSlot {
            val gua = ORDER[index]
            return GuaSlot(
                index = index,
                gua = gua,
                yaoStatus = gua.yaoStatus,
                yangCount = gua.yangCount,
            )
        }

        /** 权重裁决：过渡带内线性分摊，核心区主卦独占；返回次卦位与是否过渡带。 */
        private fun resolveWeights(
            local: Double,
            band: Double,
            weightsEnabled: Boolean,
            leftIndex: Int,
            rightIndex: Int,
        ): WeightDecision {
            // 权重关闭或硬切（带宽 0）：主卦独占，次卦取后一卦位备查。
            if (!weightsEnabled || band <= 0.0) {
                return WeightDecision(rightIndex, 1.0, 0.0, transitioning = false)
            }

            val half = band / 2.0

            // 左过渡带：前一卦（降段邻卦）权重随 local 线性上升。
            if (local < half) {
                val t = local / half
                return WeightDecision(leftIndex, t, 1.0 - t, transitioning = true)
            }

            // 右过渡带：后一卦权重随 local 线性上升，主卦权重回落。
            if (local > 1.0 - half) {
                val t = (1.0 - local) / half
                return WeightDecision(rightIndex, t, 1.0 - t, transitioning = true)
            }

            // 核心区：主卦独占高亮，次卦取后一卦位备查。
            return WeightDecision(rightIndex, 1.0, 0.0, transitioning = false)
        }

        /** 权重裁决中间结论：次卦位 + 主次权重 + 过渡带标记。 */
        private data class WeightDecision(
            val secondaryIndex: Int,
            val mainWeight: Double,
            val secondaryWeight: Double,
            val transitioning: Boolean,
        )
    }
}

/**
 * 十二消息卦条规划纯函数门面（归功能侧）：规则收口在
 * [GuaStripPlannerContract.Contract]，本对象只做门面转发，全限定嵌套类型不绕行。
 */
object GuaStripPlanner : GuaStripPlannerContract {

    /** 规划门面：委托 [GuaStripPlannerContract.Contract.plan]，纯函数无附加状态。 */
    fun plan(
        latitudeDeg: Double,
        guoxueMode: Boolean,
        stripLength: Double,
        padding: Double,
        transitionBand: Double = GuaStripPlannerContract.Contract.DEFAULT_BAND,
        weightsEnabled: Boolean = true,
    ): GuaStripPlannerContract.GuaStripResult =
        GuaStripPlannerContract.Contract.plan(
            latitudeDeg = latitudeDeg,
            guoxueMode = guoxueMode,
            stripLength = stripLength,
            padding = padding,
            transitionBand = transitionBand,
            weightsEnabled = weightsEnabled,
        )
}
