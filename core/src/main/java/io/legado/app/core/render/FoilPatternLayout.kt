package io.legado.app.core.render

import io.legado.app.core.compute.RectCells
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/**
 * 封面烫金纹样几何排布内核（纯 JVM，零平台依赖，只出线段 / 圆弧图元，不做绘制、不管文字、不管光影）。
 *
 * 本件职责：按封面尺寸与题签占位算出纹样可布区，排布三种中式纹样的图元——回纹边框
 * [FoilPatternKind.HUIWEN_BORDER]（四边回字纹 + 四角转接）、万字不到头
 * [FoilPatternKind.WANZI_CONTINUOUS]（沿周长等分、首尾闭合的连续折纹）、缠枝云纹
 * [FoilPatternKind.CHANZHI_CLOUD]（云头圆弧 + 牵枝连线）；边框按边距内缩，连续纹样按
 * 周长等分且首尾不重叠；题签占位区内的图元挖空避让；线宽随封面尺寸比例缩放并设最小可视线宽。
 *
 * 〔与 W68 题签分工〕[io.legado.app.core.compute.BookPlateLayout]（W68 书封题签）管签框 /
 * 脊签版式几何：签框位置宽高、字号档位、作者 / 卷次行位、印章预留位；本件只消费 W68 回传的
 * 题签占位矩形做避让，不算签框落格、不算字号。签框在哪、字多大归 W68，纹样图元布在哪归本件。
 *
 * 〔与 W89 压印分工〕[FoilEmbossProfile]（W89 烫金压印）管材质反光与压印明暗：镜面高光、
 * 扩散半径、压痕两侧增益、金箔色偏；本件不推演任何明暗 / 高光 / 色值，只给几何图元坐标与线宽档位。
 * 金箔怎么亮、压痕哪边明哪边暗归 W89，纹样线条走什么路径归本件。
 *
 * 〔单位口径〕栅格格，一字身 = 1 格；原点为封面左上角，x 向右、y 向下，0 起始；角度为标准
 * 数学角（0 = +x 方向，逆时针为正；屏幕 y 向下，上屏镜像归接线层解释）。决策数据不可变；
 * 无法合法落位的输入走 sealed 显式分支，禁 `null` 兜底、禁静默降级、禁空白态。阈值 / 系数集中
 * 在本对象常量区，函数体内不散落魔法数。本函数纯：不读时钟、不读平台状态、不持有可变池、
 * 不分配绘制对象；同输入两次排布逐位相等。
 */
object FoilPatternLayout {

    // ---- 常量区：阈值与系数集中一处，调参只动本区 ----

    /** 线宽随尺寸比例：取可布区较短边 × 本系数为基准线宽，封面越大纹样线越粗。 */
    const val LINE_WIDTH_RATIO: Float = 0.02f

    /** 线宽上限比例：请求的最小线宽超过较短边 × 本系数即判越界，线会粗到吞没纹样。 */
    const val MAX_LINE_WIDTH_RATIO: Float = 0.20f

    /** 最小可视线宽（格）：基准线宽低于此值抬到下限，防小封面上线细到不可见。 */
    const val MIN_LINE_WIDTH_CELLS: Float = 0.05f

    /** 连续纹样默认等分数：万字 / 云纹沿周长分多少格；0 与负值走等分数非法分支。 */
    const val DEFAULT_DIVISIONS: Int = 12

    /** 连续纹样等分数下限：至少 1 格，0 格构不成连续序列。 */
    const val MIN_DIVISIONS: Int = 1

    /** 图元数上限：单封纹样图元超此数裁剪为 [FoilPatternOutcome.Reduced]，防超长纹样压垮渲染预算。 */
    const val MAX_PRIMITIVES: Int = 400

    /** 回纹内折深比例：回字纹距外框的内折深度取较短边 × 本系数。 */
    const val FRET_DEPTH_RATIO: Float = 0.08f

    /** 云头半径比例：缠枝云纹单朵圆弧半径取较短边 × 本系数。 */
    const val CLOUD_RADIUS_RATIO: Float = 0.06f

    /** 云头扫角（弧度）：240° 云头留缺口接牵枝，不闭成整圆。 */
    const val CLOUD_SWEEP_RAD: Float = 4.1887902f // 240° = 4π/3

    /** 占位占满判定比例：题签占位覆盖可布区 ≥ 本比例即视为占满，纹样无落格空间，走 Skipped。 */
    const val OCCUPY_FULL_RATIO: Float = 0.95f

    /** 回纹侧边每格最小边长（格）：短边排不下一个回字单元时退化为单道边框线。 */
    const val FRET_MIN_UNIT_CELLS: Float = 0.8f

    /**
     * 对一书封面排布烫金纹样几何。
     *
     * 校验顺序：非有限闸 → 封面尺寸闸 → 边距闸 → 内版心闸 → 线宽闸 → 占位占满闸 →
     * 等分数闸；任一不合法直接返回对应边界态，不猜默认参数、不就近截断、不抛运行时异常。
     *
     * @param request 封面框 / 题签占位 / 纹样种类 / 等分数 / 最小线宽；占位为空表示本封无避让层。
     */
    fun plan(request: FoilPatternRequest): FoilPatternOutcome {
        val frame = request.frame

        // ① 非有限闸：NaN / ±Infinity 参与几何推演无意义，先于一切数值比较拦截。
        if (!frame.widthCells.isFinite() || !frame.heightCells.isFinite() ||
            !frame.marginCells.isFinite() || !request.minLineWidthCells.isFinite()
        ) {
            return FoilPatternOutcome.InsufficientData(
                "输入含非有限值（NaN / ±Infinity）：宽 ${frame.widthCells} 格、" +
                    "高 ${frame.heightCells} 格、边距 ${frame.marginCells} 格、" +
                    "最小线宽 ${request.minLineWidthCells} 格；须上层补有效数值后重算",
            )
        }

        // ② 封面尺寸闸：宽或高 ≤ 0 无合法尺度可落格，显式数据不足，不按 0 宽兜底。
        if (frame.widthCells <= 0f || frame.heightCells <= 0f) {
            return FoilPatternOutcome.InsufficientData(
                "封面尺寸非法：宽 ${frame.widthCells} 格、高 ${frame.heightCells} 格（宽高须 > 0）",
            )
        }

        // ③ 边距闸：负边距会把内版心推出封面之外，不就近夹到 0。
        if (frame.marginCells < 0f) {
            return FoilPatternOutcome.InsufficientData(
                "边距为负：${frame.marginCells} 格（边距须 ≥ 0）；不按 0 兜底",
            )
        }

        val innerW = frame.widthCells - 2f * frame.marginCells
        val innerH = frame.heightCells - 2f * frame.marginCells
        // ④ 内版心闸：边距扣减后宽或高为零，纹样无落格空间。
        if (innerW <= 0f || innerH <= 0f) {
            return FoilPatternOutcome.InsufficientData(
                "边距扣减后内版心为零：内宽 $innerW 格、内高 $innerH 格；" +
                    "须上层收窄边距或放宽封面",
            )
        }

        // ⑤ 线宽闸：最小线宽非正无意义；超过较短边上限比例会吞没纹样，均显式拒绝。
        val minDim = min(innerW, innerH)
        if (request.minLineWidthCells <= 0f) {
            return FoilPatternOutcome.InsufficientData(
                "最小线宽非法：${request.minLineWidthCells} 格（须 > 0）",
            )
        }
        val lineWidthCap = minDim * MAX_LINE_WIDTH_RATIO
        if (request.minLineWidthCells > lineWidthCap) {
            return FoilPatternOutcome.InsufficientData(
                "最小线宽越界：${request.minLineWidthCells} 格 > 上限 $lineWidthCap 格" +
                    "（较短边 $minDim 格 × $MAX_LINE_WIDTH_RATIO）；须上层放宽封面或下调线宽",
            )
        }
        val lineWidth = max(request.minLineWidthCells, minDim * LINE_WIDTH_RATIO)

        val innerRect = RectCells(frame.marginCells, frame.marginCells, innerW, innerH)

        // ⑥ 占位占满闸：题签占位覆盖可布区到几乎整版，纹样无落格空间，走 Skipped 而非硬排压线。
        if (coversWholeArea(innerRect, request.signPlaceholders)) {
            return FoilPatternOutcome.Skipped(
                "题签占位占满可布区：内版心 ${innerW}×${innerH} 格被占位覆盖 ≥ " +
                    "${(OCCUPY_FULL_RATIO * 100).toInt()}%；纹样无落格空间，须上层缩小题签或去掉纹样层",
            )
        }

        // ⑦ 等分数闸：连续纹样（万字 / 云纹）等分数 ≤ 0 构不成序列；边框不消费等分数。
        if (request.pattern != FoilPatternKind.HUIWEN_BORDER && request.divisions < MIN_DIVISIONS) {
            return FoilPatternOutcome.InsufficientData(
                "纹样等分数非法：${request.divisions}（须 ≥ $MIN_DIVISIONS）；" +
                    "0 等分构不成连续纹样，不静默按单点兜底",
            )
        }

        val raw = buildPrimitives(request.pattern, innerRect, lineWidth, request.divisions)
        val kept = raw.filter { primitive -> !hitsPlaceholder(primitive, request.signPlaceholders) }

        val area = FoilPatternArea(
            innerRect = innerRect,
            lineWidthCells = lineWidth,
            pattern = request.pattern,
            divisions = request.divisions,
        )

        // ⑧ 图元上限闸：超上限裁剪到 [MAX_PRIMITIVES]，回传已裁剪图元 + 原因，不静默删层。
        return if (kept.size > MAX_PRIMITIVES) {
            FoilPatternOutcome.Reduced(
                primitives = kept.take(MAX_PRIMITIVES),
                reason = "图元 ${kept.size} 个超上限 $MAX_PRIMITIVES 个，已裁剪至 $MAX_PRIMITIVES 个；" +
                    "须上层减少等分数或换简式纹样",
            )
        } else {
            FoilPatternOutcome.Laid(primitives = kept, area = area)
        }
    }

    // ---- 内部实现 ----

    /** 按纹样种类生成全部候选图元；避让与上限裁剪在 plan 统一做，本函数只出几何。 */
    private fun buildPrimitives(
        pattern: FoilPatternKind,
        rect: RectCells,
        lineWidth: Float,
        divisions: Int,
    ): List<FoilPrimitive> = when (pattern) {
        FoilPatternKind.HUIWEN_BORDER -> buildHuiwenBorder(rect, lineWidth)
        FoilPatternKind.WANZI_CONTINUOUS -> buildWanziLoop(rect, divisions)
        FoilPatternKind.CHANZHI_CLOUD -> buildChanzhiCloud(rect, divisions)
    }

    /** 回纹边框：外框四道线 + 四角转接 L 角 + 四边回字折纹单元；折深随较短边比例。 */
    private fun buildHuiwenBorder(rect: RectCells, lineWidth: Float): List<FoilPrimitive> {
        val x0 = rect.xCells
        val y0 = rect.yCells
        val x1 = x0 + rect.widthCells
        val y1 = y0 + rect.heightCells
        val depth = max(lineWidth * 2f, min(rect.widthCells, rect.heightCells) * FRET_DEPTH_RATIO)
        val out = ArrayList<FoilPrimitive>()

        // 外框四道线：顶 / 右 / 底 / 左，首尾相接成闭合矩形。
        out += FoilPrimitive.Segment(x0, y0, x1, y0)
        out += FoilPrimitive.Segment(x1, y0, x1, y1)
        out += FoilPrimitive.Segment(x1, y1, x0, y1)
        out += FoilPrimitive.Segment(x0, y1, x0, y0)

        // 四角转接：每角一道 L 形短拐（横一段竖一段），把外框线与内折回纹接起来，避免角部断线脱开。
        out += FoilPrimitive.Segment(x0, y0, x0 + depth, y0)
        out += FoilPrimitive.Segment(x0 + depth, y0, x0 + depth, y0 + depth)
        out += FoilPrimitive.Segment(x1, y0, x1, y0 + depth)
        out += FoilPrimitive.Segment(x1, y0 + depth, x1 - depth, y0 + depth)
        out += FoilPrimitive.Segment(x1, y1, x1 - depth, y1)
        out += FoilPrimitive.Segment(x1 - depth, y1, x1 - depth, y1 - depth)
        out += FoilPrimitive.Segment(x0, y1, x0, y1 - depth)
        out += FoilPrimitive.Segment(x0, y1 - depth, x0 + depth, y1 - depth)

        // 四边回字折纹：按边长等分单元，每单元一道 U 形折；排不下整单元的短边只留外框线。
        out += fretUnits(horizontal = true, fixed = y0, runStart = x0, length = rect.widthCells, depth = depth, inward = 1f)
        out += fretUnits(horizontal = true, fixed = y1, runStart = x0, length = rect.widthCells, depth = depth, inward = -1f)
        out += fretUnits(horizontal = false, fixed = x0, runStart = y0, length = rect.heightCells, depth = depth, inward = 1f)
        out += fretUnits(horizontal = false, fixed = x1, runStart = y0, length = rect.heightCells, depth = depth, inward = -1f)
        return out
    }

    /**
     * 单边回字折纹单元（四边共用同一参数化实现，避免四份镜像拷贝漂移）。
     *
     * @param horizontal true 为横边（沿 x 向，顶 / 底）；false 为竖边（沿 y 向，左 / 右）
     * @param fixed 固定轴坐标：横边为 y，竖边为 x
     * @param runStart 行走轴起点坐标
     * @param length 该边可行走长度（格）
     * @param depth 内折深度（格）
     * @param inward 内折方向：+1 向版心下 / 右，-1 向上 / 左；U 形开口朝固定边外侧
     */
    private fun fretUnits(
        horizontal: Boolean,
        fixed: Float,
        runStart: Float,
        length: Float,
        depth: Float,
        inward: Float,
    ): List<FoilPrimitive> {
        val units = floor(length / FRET_MIN_UNIT_CELLS).toInt()
        if (units < 1) return emptyList()
        val pitch = length / units
        val out = ArrayList<FoilPrimitive>(units * 3)
        repeat(units) { j ->
            val run = runStart + j * pitch
            val run2 = run + pitch * 0.6f
            val folded = fixed + depth * inward
            if (horizontal) {
                out += FoilPrimitive.Segment(run, fixed, run, folded)
                out += FoilPrimitive.Segment(run, folded, run2, folded)
                out += FoilPrimitive.Segment(run2, folded, run2, fixed)
            } else {
                out += FoilPrimitive.Segment(fixed, run, folded, run)
                out += FoilPrimitive.Segment(folded, run, folded, run2)
                out += FoilPrimitive.Segment(folded, run2, fixed, run2)
            }
        }
        return out
    }

    /**
     * 万字不到头：沿内版心周长等分 N 格，每格一道折肘（两段折线），格与格首尾相接成闭合环。
     * 第 N 格终点回到第 0 格起点，故首尾闭合不重叠；每格弧长 = 周长 / N，不越界。
     */
    private fun buildWanziLoop(rect: RectCells, divisions: Int): List<FoilPrimitive> {
        val x0 = rect.xCells
        val y0 = rect.yCells
        val w = rect.widthCells
        val h = rect.heightCells
        val perimeter = 2f * (w + h)
        val centerX = x0 + w / 2f
        val centerY = y0 + h / 2f
        // 折肘内收量：向版心中心退半步，形成万字拐的起伏；收深不超过较短边的四分之一。
        val inset = min(w, h) * 0.12f
        val out = ArrayList<FoilPrimitive>(divisions * 2)
        repeat(divisions) { i ->
            val s0 = perimeter * i / divisions
            val s1 = perimeter * (i + 1) / divisions
            val p0 = pointOnPerimeter(x0, y0, w, h, s0)
            val p1 = pointOnPerimeter(x0, y0, w, h, s1)
            val midX = (p0.x + p1.x) / 2f
            val midY = (p0.y + p1.y) / 2f
            val dirX = centerX - midX
            val dirY = centerY - midY
            val dirLen = hypot(dirX, dirY)
            val elbow = if (dirLen > 0f) {
                FoilPoint(midX + dirX / dirLen * inset, midY + dirY / dirLen * inset)
            } else {
                FoilPoint(midX, midY)
            }
            out += FoilPrimitive.Segment(p0.x, p0.y, elbow.x, elbow.y)
            out += FoilPrimitive.Segment(elbow.x, elbow.y, p1.x, p1.y)
        }
        return out
    }

    /** 缠枝云纹：N 朵云头圆弧沿内圈布点，相邻云头以牵枝短线相连；云头留缺口接枝。 */
    private fun buildChanzhiCloud(rect: RectCells, divisions: Int): List<FoilPrimitive> {
        val x0 = rect.xCells
        val y0 = rect.yCells
        val w = rect.widthCells
        val h = rect.heightCells
        val radius = min(w, h) * CLOUD_RADIUS_RATIO
        val inner = RectCells(x0 + radius, y0 + radius, w - 2f * radius, h - 2f * radius)
        val perimeter = 2f * (inner.widthCells + inner.heightCells)
        val out = ArrayList<FoilPrimitive>(divisions * 2)
        val centers = ArrayList<FoilPoint>(divisions)
        repeat(divisions) { i ->
            val s = perimeter * i / divisions
            centers += pointOnPerimeter(
                inner.xCells, inner.yCells, inner.widthCells, inner.heightCells, s,
            )
        }
        repeat(divisions) { i ->
            val c = centers[i]
            val next = centers[(i + 1) % divisions]
            val startAngle = (PI * 2.0 * i / divisions).toFloat()
            out += FoilPrimitive.Arc(c.x, c.y, radius, startAngle, CLOUD_SWEEP_RAD)
            // 牵枝：自云头缺口引向下一朵云头中心，闭合环上逐朵相连。
            out += FoilPrimitive.Segment(c.x, c.y, next.x, next.y)
        }
        return out
    }

    /** 周长取点：顺时针沿顶 → 右 → 底 → 左走，s 自动按周长取模，供闭合环首尾对接。 */
    private fun pointOnPerimeter(
        x0: Float,
        y0: Float,
        w: Float,
        h: Float,
        s: Float,
    ): FoilPoint {
        val perimeter = 2f * (w + h)
        val ss = ((s % perimeter) + perimeter) % perimeter
        return when {
            ss < w -> FoilPoint(x0 + ss, y0)
            ss < w + h -> FoilPoint(x0 + w, y0 + (ss - w))
            ss < 2f * w + h -> FoilPoint(x0 + w - (ss - w - h), y0 + h)
            else -> FoilPoint(x0, y0 + h - (ss - 2f * w - h))
        }
    }

    /** 占位是否占满可布区：任一占位覆盖内版心面积 ≥ [OCCUPY_FULL_RATIO] 即判占满。 */
    private fun coversWholeArea(rect: RectCells, placeholders: List<RectCells>): Boolean {
        val area = rect.widthCells * rect.heightCells
        if (area <= 0f) return true
        return placeholders.any { ph ->
            val overlapW = minOf(rect.xCells + rect.widthCells, ph.xCells + ph.widthCells) -
                maxOf(rect.xCells, ph.xCells)
            val overlapH = minOf(rect.yCells + rect.heightCells, ph.yCells + ph.heightCells) -
                maxOf(rect.yCells, ph.yCells)
            if (overlapW <= 0f || overlapH <= 0f) return@any false
            overlapW * overlapH >= area * OCCUPY_FULL_RATIO
        }
    }

    /** 图元是否压入任一占位矩形：线段 / 圆弧取外接盒与占位相交即避让挖空。 */
    private fun hitsPlaceholder(primitive: FoilPrimitive, placeholders: List<RectCells>): Boolean {
        if (placeholders.isEmpty()) return false
        val bbox = when (primitive) {
            is FoilPrimitive.Segment -> RectCells(
                min(primitive.x1, primitive.x2),
                min(primitive.y1, primitive.y2),
                abs(primitive.x2 - primitive.x1),
                abs(primitive.y2 - primitive.y1),
            )
            is FoilPrimitive.Arc -> RectCells(
                primitive.cx - primitive.radius,
                primitive.cy - primitive.radius,
                primitive.radius * 2f,
                primitive.radius * 2f,
            )
        }
        return placeholders.any { it.intersects(bbox) }
    }
}

/** 封面框输入（不可变纯数据）。 */
data class FoilCoverFrame(
    /** 封面宽（格），必须 > 0。 */
    val widthCells: Float,
    /** 封面高（格），必须 > 0。 */
    val heightCells: Float,
    /** 四周边距（格），必须 ≥ 0；纹样可布区在边距内缩之后。 */
    val marginCells: Float,
)

/**
 * 纹样排布输入（不可变纯数据）。
 *
 * @param frame 封面框尺寸与边距。
 * @param signPlaceholders 题签占位矩形（取自 W68 签框落位）；空列表表示本封无避让层。
 * @param pattern 纹样种类；回纹边框不消费 [divisions]，万字 / 云纹按其等分周长。
 * @param divisions 连续纹样等分数；边框可缺省，连续纹样须 ≥ [FoilPatternLayout.MIN_DIVISIONS]。
 * @param minLineWidthCells 最小可视线宽（格）；基准线宽低于此值抬到下限，越上限走数据不足分支。
 */
data class FoilPatternRequest(
    val frame: FoilCoverFrame,
    val signPlaceholders: List<RectCells> = emptyList(),
    val pattern: FoilPatternKind,
    val divisions: Int = FoilPatternLayout.DEFAULT_DIVISIONS,
    val minLineWidthCells: Float = FoilPatternLayout.MIN_LINE_WIDTH_CELLS,
)

/** 三种中式纹样：回纹边框（边饰）、万字不到头（连续折纹环）、缠枝云纹（云头 + 牵枝）。 */
enum class FoilPatternKind {
    /** 回纹边框：四边回字折纹 + 四角 L 形转接，布在可布区边缘。 */ HUIWEN_BORDER,

    /** 万字不到头：沿周长等分的折肘连续环，首尾闭合不重叠。 */ WANZI_CONTINUOUS,

    /** 缠枝云纹：云头圆弧沿内圈布点，牵枝短线逐朵相连。 */ CHANZHI_CLOUD,
}

/** 二维格坐标点（不可变纯数据；core 不绑定平台 Point 类型）。 */
data class FoilPoint(val x: Float, val y: Float)

/**
 * 纹样可布区快照（不可变；上层渲染层逐块消费，拿不到内核可变状态）。
 *
 * @param innerRect 边距内缩后的可布区矩形；题签占位在其上挖空。
 * @param lineWidthCells 本封纹样线宽（格，已抬到最小可视线宽下限）。
 * @param pattern 本次排布的纹样种类。
 * @param divisions 连续纹样等分数；边框为缺省值。
 */
data class FoilPatternArea(
    val innerRect: RectCells,
    val lineWidthCells: Float,
    val pattern: FoilPatternKind,
    val divisions: Int,
)

/** 纹样图元：只有线段与圆弧两种，颜色 / 粗细取值 / 填充归后置皮肤层与渲染层。 */
sealed interface FoilPrimitive {

    /** 直线段（格坐标）。@param x1 y1 起点；@param x2 y2 终点。 */
    data class Segment(
        val x1: Float,
        val y1: Float,
        val x2: Float,
        val y2: Float,
    ) : FoilPrimitive

    /**
     * 圆弧（格坐标，标准数学角）。
     *
     * @param cx cy 圆心；@param radius 半径（格）
     * @param startAngleRad 起始角（弧度，0 = +x，逆时针为正）
     * @param sweepAngleRad 扫角（弧度）；正为逆时针，负为顺时针
     */
    data class Arc(
        val cx: Float,
        val cy: Float,
        val radius: Float,
        val startAngleRad: Float,
        val sweepAngleRad: Float,
    ) : FoilPrimitive
}

/**
 * 纹样排布封闭结果四态，禁 null 兜底；每个边界态都带可读原因。
 * [Laid] 正常安放；[Reduced] 图元超上限已裁剪；[Skipped] 无落格空间跳过；
 * [InsufficientData] 输入非法 / 信息量不足。
 */
sealed interface FoilPatternOutcome {

    /** 正常安放：[primitives] 为避让挖空后的图元序列，[area] 为可布区与线宽档位快照。 */
    data class Laid(
        val primitives: List<FoilPrimitive>,
        val area: FoilPatternArea,
    ) : FoilPatternOutcome

    /** 图元超上限：[primitives] 为裁剪后的图元（条数 = [FoilPatternLayout.MAX_PRIMITIVES]），[reason] 写明裁剪口径。 */
    data class Reduced(
        val primitives: List<FoilPrimitive>,
        val reason: String,
    ) : FoilPatternOutcome

    /** 规则内无落格空间：如题签占位占满可布区；[reason] 说明回补要求。 */
    data class Skipped(val reason: String) : FoilPatternOutcome

    /** 数据不足 / 输入非法：尺寸 ≤ 0、负边距、线宽越界、等分数 ≤ 0、非有限值；[reason] 非空。 */
    data class InsufficientData(val reason: String) : FoilPatternOutcome
}
