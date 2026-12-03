package io.legado.app.core.compute

import kotlin.math.floor

/**
 * 卷轴装裱版式与天头地脚纯 JVM 内核（零 Android / ui 依赖，只出几何与档位，不做绘制）。
 *
 * 分工口径（三件各管一层，避免与既有版式件混淆）：
 * - [PrefaceLayoutContract]（W35 卷首题解）管书内卷首 / 回前内页题解块与插图题跋落位，
 *   决策单位是内页版心块（标题 / 副题 / 落款 / 印章 / 题跋）；
 * - [ExcerptCardSnapshot]（W67 摘录卡）管单张分享卡三段排版与档位缩放，决策单位是卡片横向带
 *   （正文 / 出处 / 落款），不跨页；
 * - 本件管轴面装裱：天头 / 地脚比例、左右隔水、包首 / 拖尾占位、正文版心在轴面上的居中度、
 *   天杆 / 地杆直径与插轴位置、展开度（0 = 全卷收起，1 = 全展）到可见卷面区间的映射，以及按
 *   轴面宽高比选择横卷 / 立轴两式。本件不碰内页题解块，不出卡片分段带；墨色、绢面纹理、
 *   暖金辉光、杆首流苏与 Canvas 绘制归接线 / 视觉层另单。
 *
 * 〔单位口径〕栅格格（一字身 = 1 格），与 [PrefaceLayoutContract] / [ExcerptCardSnapshot] 同口径，
 * 不做 px / dp / sp 换算；轴面坐标原点为左上角，x 向右、y 向下，0 起始；卷长轴局部坐标 u 自
 * 包首端起算，向拖尾端递增。决策数据不可变；非法输入走 sealed 显式分支，禁 `null` 兜底、
 * 禁静默降级、禁空白态。阈值 / 系数集中在本对象常量区，函数体内不散落魔法数。
 */
object ScrollMountLayout {

    // ---- 常量区：阈值与系数集中一处，调参只动本区 ----

    /** 标称正文行高（格）：容量测算按一行一字身余 0.2 格气口；实际字号 / 行距归皮肤层，本件只判行数容不容得下。 */
    const val NOMINAL_LINE_HEIGHT_CELLS: Float = 1.2f

    /** 横卷宽高比分界：宽 / 高 ≥ 此值取横卷（手卷），否则取立轴（挂轴）。1.0 即方形与横宽归横卷。 */
    const val ASPECT_HAND_SCROLL: Float = 1.0f

    /** 轴杆直径占轴面高比例：天杆 / 地杆直径随轴面高缩放；横卷杆径同样按轴面高（短边口径）推算。 */
    const val ROD_DIAMETER_RATIO: Float = 0.08f

    /** 浮点比较容差（格）：居中与比例除累计误差约 1e-6，留此容差避免恰好贴边被误判偏心 / 溢出。 */
    const val SQUEEZE_EPSILON: Float = 1e-6f

    /**
     * 对一幅卷轴出版面装裱决策。
     *
     * 校验顺序：轴面尺度闸 → 正文行数闸 → 天头地脚比例闸 → 隔水宽闸 → 包首 / 拖尾闸 →
     * 展开度有限性闸 → 式别选择 → 版心几何 → 容量闸 → 展开区间映射。任一非法维度落
     * [ScrollMountLayoutResult.InsufficientData]；展开度越界夹取到 [0,1] 后落
     * [ScrollMountLayoutResult.Clamped]；两式几何均容不下正文落 [ScrollMountLayoutResult.Unsupported]。
     *
     * @param spec 轴面尺寸、装裱比例、占位、展开度与请求式别；`requestedForm` 为 `null` 时按宽高比自动选式。
     */
    fun plan(spec: ScrollMountSpec): ScrollMountLayoutResult {
        // ① 轴面宽 / 高 ≤0：无合法尺度可落格；0 与负值分别写明，不按 0 宽兜底。
        if (spec.axisWidthCells <= 0f || spec.axisHeightCells <= 0f) {
            val reason = if (spec.axisWidthCells < 0f || spec.axisHeightCells < 0f) {
                "负轴面：宽 ${spec.axisWidthCells} 格、高 ${spec.axisHeightCells} 格（含负值），字段非法"
            } else {
                "轴面为 0：宽 ${spec.axisWidthCells} 格、高 ${spec.axisHeightCells} 格，面无法落格"
            }
            return ScrollMountLayoutResult.InsufficientData(reason)
        }
        // ② 正文行数 0 或负：无正文可裱，不产出空卷兜底。
        if (spec.bodyLines <= 0) {
            return ScrollMountLayoutResult.InsufficientData(
                "正文行数非法：${spec.bodyLines} 行（须 ≥ 1），须上层回传有效行数",
            )
        }
        // ③ 天头 / 地脚比例负值：几何无意义，不按 0 静默兜底。
        if (spec.topMarginRatio < 0f || spec.bottomMarginRatio < 0f) {
            return ScrollMountLayoutResult.InsufficientData(
                "留白比例为负：天头 ${spec.topMarginRatio}、地脚 ${spec.bottomMarginRatio}（均须 ≥ 0）",
            )
        }
        // ④ 天头 + 地脚 ≥1：正文版心纵向无剩余高度，比例非法显式分支。
        if (spec.topMarginRatio + spec.bottomMarginRatio >= 1f - SQUEEZE_EPSILON) {
            return ScrollMountLayoutResult.InsufficientData(
                "留白比例超限：天头 ${pct(spec.topMarginRatio)} + 地脚 ${pct(spec.bottomMarginRatio)} " +
                    "≥ 100%，正文版心无剩余高度；须上层收窄天头 / 地脚",
            )
        }
        // ⑤ 隔水宽 <0：左右隔水为负会把版心宽算成越界宽度，非法输入不收容。
        if (spec.borderWidthCells < 0f) {
            return ScrollMountLayoutResult.InsufficientData(
                "隔水宽为 ${spec.borderWidthCells} 格（< 0），须上层回传非负隔水宽",
            )
        }
        // ⑥ 包首 / 拖尾占位负值无几何意义；非负占位计入卷长预算。
        if (spec.headWrapperCells < 0f || spec.tailCells < 0f) {
            return ScrollMountLayoutResult.InsufficientData(
                "占位为负：包首 ${spec.headWrapperCells} 格、拖尾 ${spec.tailCells} 格（均须 ≥ 0）",
            )
        }
        // ⑦ 展开度非有限值（NaN / Inf）无法映射可见区间，不猜默认收起或全展。
        if (!spec.expansion.isFinite()) {
            return ScrollMountLayoutResult.InsufficientData(
                "展开度非有限值：${spec.expansion}（须为有限数），须上层回传 0..1 之间的展开度",
            )
        }

        // 展开度越界：夹取到 [0,1]，仍出装裱布局，Clamped 态注明夹取成因；不静默按 0 或 1 兜底。
        var clampedReason = ""
        val fraction = when {
            spec.expansion < 0f -> {
                clampedReason = "展开度 ${spec.expansion} < 0，已夹取至全卷收起（0）"
                0f
            }
            spec.expansion > 1f -> {
                clampedReason = "展开度 ${spec.expansion} > 1，已夹取至全展（1）"
                1f
            }
            else -> spec.expansion
        }

        // ⑧ 式别：请求式别优先；未指定按宽高比自动选横卷 / 立轴。
        val aspect = spec.axisWidthCells / spec.axisHeightCells
        val form = spec.requestedForm ?: if (aspect >= ASPECT_HAND_SCROLL) {
            MountForm.HAND_SCROLL
        } else {
            MountForm.HANGING_SCROLL
        }

        // ⑨ 版心几何：天头 / 地脚沿高分摊，左右隔水沿宽扣减；版心在轴面上水平居中。
        val topMargin = spec.axisHeightCells * spec.topMarginRatio
        val bottomMargin = spec.axisHeightCells * spec.bottomMarginRatio
        val bodyHeight = spec.axisHeightCells - topMargin - bottomMargin
        val bodyWidth = spec.axisWidthCells - 2f * spec.borderWidthCells
        if (bodyWidth <= SQUEEZE_EPSILON || bodyHeight <= SQUEEZE_EPSILON) {
            return ScrollMountLayoutResult.InsufficientData(
                "版心无可用位置：隔水双边后宽 $bodyWidth 格、留白后高 $bodyHeight 格（≤ 0）；" +
                    "须上层收窄隔水或天头地脚",
            )
        }
        val bodyX = (spec.axisWidthCells - bodyWidth) / 2f
        val bodyY = topMargin
        val bodyRect = RectCells(bodyX, bodyY, bodyWidth, bodyHeight)

        // ⑩ 容量闸：标称行高下版心可容行数；超容量两式几何均落不下，落 Unsupported 交上层回排。
        val capacityLines = floor(bodyHeight / NOMINAL_LINE_HEIGHT_CELLS).toInt()
        if (spec.bodyLines > capacityLines) {
            return ScrollMountLayoutResult.Unsupported(
                "正文 ${spec.bodyLines} 行超版心容量 $capacityLines 行（标称行高 " +
                    "$NOMINAL_LINE_HEIGHT_CELLS 格），横卷 / 立轴两式均落不下；须上层减行、放大轴面或改式",
            )
        }

        // ⑪ 包首 / 拖尾占位矩形：横卷沿宽（包首居右、拖尾居左），立轴沿高（包首居上、拖尾居下）。
        val bands = mountBands(spec, form)

        // ⑫ 轴杆：天杆贴包首端边、地杆贴拖尾端边；杆径 = 轴面高 × 杆径比例，锚点为该端边中点。
        val rods = rodsOf(spec, form)

        // ⑬ 卷长与展开映射：卷长轴局部坐标 u 自包首端起算；可见区间自包首端展开 fraction × 卷长。
        val bodyLength = if (form == MountForm.HAND_SCROLL) bodyWidth else bodyHeight
        val totalLength = spec.headWrapperCells + bodyLength + spec.tailCells
        val visibleEnd = totalLength * fraction
        val band = VisibleBand(
            startCells = 0f,
            endCells = visibleEnd,
            lengthCells = visibleEnd,
            bodyStartCells = spec.headWrapperCells,
            bodyEndCells = spec.headWrapperCells + bodyLength,
        )

        val scroll = MountedScroll(
            form = form,
            axisWidthCells = spec.axisWidthCells,
            axisHeightCells = spec.axisHeightCells,
            aspectRatio = aspect,
            bodyLines = spec.bodyLines,
            capacityLines = capacityLines,
            topMarginCells = topMargin,
            bottomMarginCells = bottomMargin,
            borderWidthCells = spec.borderWidthCells,
            bodyRect = bodyRect,
            wrapperRect = bands.first,
            tailRect = bands.second,
            rods = rods,
            totalLengthCells = totalLength,
            visibleBand = band,
        )

        return if (clampedReason.isNotEmpty()) {
            ScrollMountLayoutResult.Clamped(scroll, clampedReason)
        } else {
            ScrollMountLayoutResult.Mounted(scroll, fraction)
        }
    }

    // ---- 内部实现 ----

    /** 包首 / 拖尾带矩形：横卷左右分列，立轴上下分列；占位为 0 时矩形宽 / 高为 0，不凭空占位。 */
    private fun mountBands(spec: ScrollMountSpec, form: MountForm): Pair<RectCells, RectCells> {
        return if (form == MountForm.HAND_SCROLL) {
            val wrapper = RectCells(
                xCells = spec.axisWidthCells - spec.headWrapperCells,
                yCells = 0f,
                widthCells = spec.headWrapperCells,
                heightCells = spec.axisHeightCells,
            )
            val tail = RectCells(0f, 0f, spec.tailCells, spec.axisHeightCells)
            wrapper to tail
        } else {
            val wrapper = RectCells(0f, 0f, spec.axisWidthCells, spec.headWrapperCells)
            val tail = RectCells(
                xCells = 0f,
                yCells = spec.axisHeightCells - spec.tailCells,
                widthCells = spec.axisWidthCells,
                heightCells = spec.tailCells,
            )
            wrapper to tail
        }
    }

    /** 轴杆两根：天杆（包首端）与地杆（拖尾端）；杆径随轴面高缩放，锚点为该端边中点。 */
    private fun rodsOf(spec: ScrollMountSpec, form: MountForm): List<MountRod> {
        val diameter = spec.axisHeightCells * ROD_DIAMETER_RATIO
        return if (form == MountForm.HAND_SCROLL) {
            listOf(
                MountRod(RodKind.HEAVEN_ROD, diameter, spec.axisWidthCells, spec.axisHeightCells / 2f),
                MountRod(RodKind.EARTH_ROD, diameter, 0f, spec.axisHeightCells / 2f),
            )
        } else {
            listOf(
                MountRod(RodKind.HEAVEN_ROD, diameter, spec.axisWidthCells / 2f, 0f),
                MountRod(RodKind.EARTH_ROD, diameter, spec.axisWidthCells / 2f, spec.axisHeightCells),
            )
        }
    }

    /** 比例格式化：仅用于原因文案，不参与几何判定。 */
    private fun pct(ratio: Float): String = "${"%.0f".format(ratio * 100)}%"
}

/** 卷轴式别：横卷（手卷，横向展开）/ 立轴（挂轴，竖向展开）。 */
enum class MountForm {
    /** 横卷：宽 ≥ 高，卷长轴沿水平方向，包首居右、拖尾居左。 */
    HAND_SCROLL,
    /** 立轴：高 > 宽，卷长轴沿竖直方向，包首居上、拖尾居下。 */
    HANGING_SCROLL,
}

/** 轴杆种类：天杆（包首端）/ 地杆（拖尾端）；横卷下分别对应右端杆与左端杆。 */
enum class RodKind {
    /** 天杆：卷首端杆，立轴居上、横卷居右。 */
    HEAVEN_ROD,
    /** 地杆：卷尾端杆，立轴居下、横卷居左。 */
    EARTH_ROD,
}

/**
 * 装裱规格输入（不可变纯数据；判定函数只读它）。
 *
 * @param axisWidthCells 轴面宽（格），必须 > 0；非正走 [ScrollMountLayoutResult.InsufficientData]。
 * @param axisHeightCells 轴面高（格），必须 > 0；非正同上。
 * @param bodyLines 正文行数，必须 ≥ 1；0 / 负走数据不足分支。
 * @param topMarginRatio 天头占轴面高比例，必须 ≥ 0；与地脚之和须 < 1，否则比例非法。
 * @param bottomMarginRatio 地脚占轴面高比例，必须 ≥ 0；与天头之和须 < 1。
 * @param borderWidthCells 左右隔水宽（格，每侧），必须 ≥ 0；负值走数据不足分支。
 * @param headWrapperCells 包首占位长（格），横卷居右、立轴居上；必须 ≥ 0。
 * @param tailCells 拖尾占位长（格），横卷居左、立轴居下；必须 ≥ 0。
 * @param expansion 展开度，0 = 全卷收起、1 = 全展；越界夹取到 [0,1] 后落 [ScrollMountLayoutResult.Clamped]。
 * @param requestedForm 请求式别；`null` 表示按轴面宽高比自动选横卷 / 立轴。
 */
data class ScrollMountSpec(
    val axisWidthCells: Float,
    val axisHeightCells: Float,
    val bodyLines: Int,
    val topMarginRatio: Float,
    val bottomMarginRatio: Float,
    val borderWidthCells: Float,
    val headWrapperCells: Float,
    val tailCells: Float,
    val expansion: Float,
    val requestedForm: MountForm? = null,
)

/**
 * 轴杆（不可变纯几何）。
 *
 * @param kind 天杆 / 地杆。
 * @param diameterCells 杆径（格），按轴面高 × [ScrollMountLayout.ROD_DIAMETER_RATIO] 推算。
 * @param anchorX 插轴锚点 x（格，轴面坐标），为该端边中点。
 * @param anchorY 插轴锚点 y（格，轴面坐标），为该端边中点。
 */
data class MountRod(
    val kind: RodKind,
    val diameterCells: Float,
    val anchorX: Float,
    val anchorY: Float,
)

/**
 * 展开可见卷面区间（卷长轴局部坐标，u 自包首端起算）。
 *
 * @param startCells 可见区间起点（恒为 0，自包首端展开）。
 * @param endCells 可见区间终点（= 展开度 × 卷长）。
 * @param lengthCells 可见卷面长度（格）。
 * @param bodyStartCells 正文版心在卷长轴上的起点（包首占位之后）。
 * @param bodyEndCells 正文版心在卷长轴上的终点。
 */
data class VisibleBand(
    val startCells: Float,
    val endCells: Float,
    val lengthCells: Float,
    val bodyStartCells: Float,
    val bodyEndCells: Float,
)

/**
 * 装裱布局决策（不可变纯数据；四态结果的载荷）。
 * 视觉样式不在本件：绢面纹理、墨色、暖金辉光、杆首流苏与 Canvas 绘制归后置皮肤 / 接线层。
 *
 * @param form 落定的式别（横卷 / 立轴）。
 * @param axisWidthCells 轴面总宽（格）。
 * @param axisHeightCells 轴面总高（格）。
 * @param aspectRatio 轴面宽高比（宽 / 高）。
 * @param bodyLines 正文行数（输入回传）。
 * @param capacityLines 版心可容行数（标称行高折算，≥ [bodyLines] 才进入装裱）。
 * @param topMarginCells 天头高（格）。
 * @param bottomMarginCells 地脚高（格）。
 * @param borderWidthCells 每侧隔水宽（格）。
 * @param bodyRect 正文版心矩形（轴面坐标，水平居中）。
 * @param wrapperRect 包首占位矩形。
 * @param tailRect 拖尾占位矩形。
 * @param rods 天杆 / 地杆两根。
 * @param totalLengthCells 卷长轴总长度（包首 + 正文卷长 + 拖尾）。
 * @param visibleBand 当前展开度下的可见卷面区间。
 */
data class MountedScroll(
    val form: MountForm,
    val axisWidthCells: Float,
    val axisHeightCells: Float,
    val aspectRatio: Float,
    val bodyLines: Int,
    val capacityLines: Int,
    val topMarginCells: Float,
    val bottomMarginCells: Float,
    val borderWidthCells: Float,
    val bodyRect: RectCells,
    val wrapperRect: RectCells,
    val tailRect: RectCells,
    val rods: List<MountRod>,
    val totalLengthCells: Float,
    val visibleBand: VisibleBand,
)

/**
 * 卷轴装裱决策封闭结果：正常装裱 / 展开度越界夹取 / 两式均不可容 / 数据不足 四态互斥，禁 `null`。
 * 轴面绘制、绢面纹理与展开动画接线不在本件：归接线层另单。
 */
sealed class ScrollMountLayoutResult {

    /**
     * 正常装裱：式别、版心、占位、轴杆与可见区间均合法落定。
     *
     * @param scroll 落定的装裱布局决策。
     * @param fraction 实际展开度（恒在 [0,1]）。
     */
    data class Mounted(
        val scroll: MountedScroll,
        val fraction: Float,
    ) : ScrollMountLayoutResult()

    /**
     * 夹取后装裱：展开度越界已夹取到 [0,1]，布局仍成立；本态不得被解释为「展开度原本合法」。
     *
     * @param scroll 夹取后的装裱布局决策。
     * @param reason 夹取成因与边界值（中文短句，含数值与处置方向）。
     */
    data class Clamped(
        val scroll: MountedScroll,
        val reason: String,
    ) : ScrollMountLayoutResult()

    /**
     * 不可装裱：版心行数超两式容量，几何规则内无方案，须上层减行、放大轴面或改式回排。
     */
    data class Unsupported(val reason: String) : ScrollMountLayoutResult()

    /**
     * 数据不足 / 输入非法：轴面宽高 ≤0、行数 0、留白和 ≥1、隔水 <0、占位负、展开度非有限；
     * 上层须先补数据再排，不得猜默认位置兜底。
     */
    data class InsufficientData(val reason: String) : ScrollMountLayoutResult()
}
