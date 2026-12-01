package io.legado.app.core.compute

import kotlin.math.maxOf
import kotlin.math.min
import kotlin.math.minOf

/**
 * 纸张裁切与出血位版面口径（纯 JVM 内核，零 Android / ui 依赖，只出几何与标记，不做绘制）。
 *
 * 〔三层套盒口径〕由外到内依次为：出血框 [TrimBleedBoxes.bleedBox]（外扩装饰区，裁掉）、
 * 成品框 [TrimBleedBoxes.trimBox]（切后可见，即裁切矩形）、安全框 [TrimBleedBoxes.safeBox]
 * （批注、页码、关键文字不得越过的内线），最内是版心 [TrimBleedBoxes.bodyBox]（正文可排区）。
 * 坐标原点为出血框左上，x 向右、y 向下；单位为中性版面单位（与上层装裱 / 渲染管线同口径，本件不折算 pt / dp）。
 *
 * 〔装订与对页口径〕装订侧（内边）白边 = 切口侧外白边 + 书脊占位 [TrimBleedSpec.gutter]，内边恒宽于外边；
 * 对页左右页按书脊方位镜像：RIGHT 页书脊在左，LEFT 页书脊在右，版心左右翻转、天头地脚不动；SINGLE 无镜像。
 *
 * 〔分工口径〕W82 [MarginNoteLayout] 管页边批注落位与引线几何，W59
 * [io.legado.app.core.render.PageShadowContract] 管书页厚度与投影参数；本件只出套盒、裁切矩形与装饰
 * 溢出标记——不排批注、不画页影、不合成 Canvas。批注越安全线由本件 [fitsSafeArea] 判定，排框仍归 W82。
 *
 * 〔边界口径·冻结〕成品尺寸 ≤ 0、出血边为负、安全边超成品、装订宽越界、版心算负、输入含 NaN / ±Infinity，
 * 一律落 [TrimBleedResult.InsufficientData] 显式分支，禁 `null` 兜底、禁静默降级；出血边超比例上限夹取到
 * 上限并落 [TrimBleedResult.Clamped]。本对象纯函数：不读时钟、不读平台状态、不改入参。
 */
object PageTrimBleed {

    // ---- 常量区：阈值与系数集中一处，调参只动本区 ----

    /** 浮点比较容差（版面单位）：贴边判定留余量，避免恰好压边被误判溢出。 */
    const val SQUEEZE_EPSILON: Float = 1e-6f

    /**
     * 出血边占成品短边的比例上限：出血是裁切余量，不该吃掉近半张纸；超此比例夹取到上限并落 [TrimBleedResult.Clamped]。
     * 〔为什么定 1/8〕传统印刷出血约为成品短边 1/10～1/8，取 1/8 留出云纹 / 边框压边余地。
     */
    const val MAX_BLEED_RATIO: Float = 0.125f

    /**
     * 套盒求解入口：先校验有限性与各项尺度闸，再由外到内算出血 / 成品 / 安全 / 版心四框，
     * 按页型落 Composed / Mirrored；出血边触顶落 Clamped；任一非法落 InsufficientData。
     *
     * @param spec 裁切出血规格（成品尺度、出血、安全、白边、装订占位、页型）
     * @return 封闭结果四态，禁 `null`；纯函数同规格两次结果确定一致
     */
    fun compose(spec: TrimBleedSpec): TrimBleedResult {
        validateFinite(spec)?.let { return it }
        validateGeometry(spec)?.let { return it }

        val bleedCap = min(spec.finishedWidth, spec.finishedHeight) * MAX_BLEED_RATIO
        val clampedReasons = mutableListOf<String>()

        // 出血边触顶夹取：申请值超短边比例上限时按上限外扩，超出部分不铺出血框。
        val bleedApplied = if (spec.bleed > bleedCap + SQUEEZE_EPSILON) {
            clampedReasons.add(
                "出血边申请 ${spec.bleed} 超成品短边比例上限 " +
                    "${(MAX_BLEED_RATIO * 100).toInt()}%（上限 ${"%.3f".format(bleedCap)}），已夹取到出血上限",
            )
            bleedCap
        } else {
            spec.bleed
        }

        val boxes = buildBoxes(spec, bleedApplied)
        val gutter = GutterInfo(
            spineSide = spineSideOf(spec.side),
            gutterRequested = spec.gutter,
            gutterApplied = spec.gutter,
            innerWhite = spec.outerMargin + spec.gutter,
            outerWhite = spec.outerMargin,
        )

        return when (spec.side) {
            PageSide.SINGLE -> if (clampedReasons.isEmpty()) {
                TrimBleedResult.Composed(boxes, gutter)
            } else {
                TrimBleedResult.Clamped(boxes, gutter, clampedReasons.joinToString("；"))
            }
            PageSide.LEFT, PageSide.RIGHT -> TrimBleedResult.Mirrored(
                boxes = boxes,
                side = spec.side,
                gutter = gutter,
                reason = "对页镜像：装订内边朝向书脊，左右页白边内外翻转；天头地脚不翻转",
            )
        }
    }

    /** 有限性闸：任一数值字段为 NaN / ±Infinity 不参与几何计算，落数据不足。 */
    private fun validateFinite(spec: TrimBleedSpec): TrimBleedResult.InsufficientData? {
        val fields = listOf(
            spec.finishedWidth, spec.finishedHeight, spec.bleed, spec.safety,
            spec.outerMargin, spec.gutter, spec.topMargin, spec.bottomMargin,
        )
        if (fields.any { !it.isFinite() }) {
            return TrimBleedResult.InsufficientData(
                "输入含非有限值（NaN / ±Infinity）：成品宽 ${spec.finishedWidth}、高 ${spec.finishedHeight}、" +
                    "出血 ${spec.bleed}、安全 ${spec.safety}、外白边 ${spec.outerMargin}、装订占位 ${spec.gutter}、" +
                    "天头 ${spec.topMargin}、地脚 ${spec.bottomMargin}；须上层补有效采样后重算",
            )
        }
        return null
    }

    /** 几何尺度闸：按成品 → 出血 → 安全 → 白边 / 装订 → 版心顺序逐条显式拒绝；任一闸不合法直接返回原因，不就近截断、不取默认兜底。 */
    private fun validateGeometry(spec: TrimBleedSpec): TrimBleedResult.InsufficientData? {
        if (spec.finishedWidth <= SQUEEZE_EPSILON || spec.finishedHeight <= SQUEEZE_EPSILON) {
            return TrimBleedResult.InsufficientData(
                "成品尺寸非法：宽 ${spec.finishedWidth}、高 ${spec.finishedHeight}（须 > 0）；" +
                    "成品框 ≤ 0 时裁切矩形与三层套盒无定义",
            )
        }
        if (spec.bleed < -SQUEEZE_EPSILON) {
            return TrimBleedResult.InsufficientData(
                "出血边为负：${spec.bleed}（须 ≥ 0）；出血框是成品框外扩量，负向外扩在印刷口径中无对应区域",
            )
        }
        val halfWidth = spec.finishedWidth / 2f
        val halfHeight = spec.finishedHeight / 2f
        if (spec.safety >= halfWidth - SQUEEZE_EPSILON || spec.safety >= halfHeight - SQUEEZE_EPSILON) {
            return TrimBleedResult.InsufficientData(
                "安全边超成品：安全边 ${spec.safety}，成品宽半幅 $halfWidth、高半幅 $halfHeight；" +
                    "安全边 ≥ 半幅时安全框退化为线 / 空，版心无可用内线",
            )
        }
        if (spec.outerMargin < -SQUEEZE_EPSILON ||
            spec.topMargin < -SQUEEZE_EPSILON ||
            spec.bottomMargin < -SQUEEZE_EPSILON
        ) {
            return TrimBleedResult.InsufficientData(
                "白边为负：外白边 ${spec.outerMargin}、天头 ${spec.topMargin}、地脚 ${spec.bottomMargin}（须 ≥ 0）",
            )
        }
        if (spec.gutter < -SQUEEZE_EPSILON) {
            return TrimBleedResult.InsufficientData(
                "装订宽越界：书脊占位 ${spec.gutter} 为负（须 ≥ 0）；装订侧只能比外侧更宽，不可内缩",
            )
        }

        val safeWidth = spec.finishedWidth - 2f * spec.safety
        val safeHeight = spec.finishedHeight - 2f * spec.safety
        val innerWhite = spec.outerMargin + spec.gutter
        val bodyWidth = safeWidth - spec.outerMargin - innerWhite
        val bodyHeight = safeHeight - spec.topMargin - spec.bottomMargin
        if (bodyWidth <= SQUEEZE_EPSILON || bodyHeight <= SQUEEZE_EPSILON) {
            return TrimBleedResult.InsufficientData(
                "版心算负：安全区宽 $safeWidth、高 $safeHeight，扣外白边 ${spec.outerMargin}、" +
                    "内白边 $innerWhite、天头 ${spec.topMargin}、地脚 ${spec.bottomMargin} 后，" +
                    "版心宽 $bodyWidth、高 $bodyHeight（须 > 0）；白边 / 装订占位须给正文留出可排区",
            )
        }
        return null
    }

    /** 由外到内装配四框：出血框以原点起算，成品 / 安全框按出血与安全边内缩，版心按页型落位。 */
    private fun buildBoxes(spec: TrimBleedSpec, bleedApplied: Float): TrimBleedBoxes {
        val bleedBox = RectTrim(
            x = 0f, y = 0f,
            width = spec.finishedWidth + 2f * bleedApplied,
            height = spec.finishedHeight + 2f * bleedApplied,
        )
        val trimBox = RectTrim(
            x = bleedApplied, y = bleedApplied,
            width = spec.finishedWidth, height = spec.finishedHeight,
        )
        val safeBox = RectTrim(
            x = bleedApplied + spec.safety,
            y = bleedApplied + spec.safety,
            width = spec.finishedWidth - 2f * spec.safety,
            height = spec.finishedHeight - 2f * spec.safety,
        )

        val innerWhite = spec.outerMargin + spec.gutter
        val bodyWidth = safeBox.width - spec.outerMargin - innerWhite
        val bodyHeight = safeBox.height - spec.topMargin - spec.bottomMargin
        val bodyX = when (spec.side) {
            // RIGHT 页书脊在左：版心先让内白边，外侧留切口白边。
            PageSide.RIGHT -> safeBox.x + innerWhite
            // LEFT 页书脊在右：版心先让外侧白边，内侧装订宽落在右边。
            PageSide.LEFT -> safeBox.x + spec.outerMargin
            // 单页无书脊：装订占位并入左侧白边，左右不再镜像翻转。
            PageSide.SINGLE -> safeBox.x + spec.outerMargin + spec.gutter
        }
        val bodyBox = RectTrim(
            x = bodyX,
            y = safeBox.y + spec.topMargin,
            width = bodyWidth,
            height = bodyHeight,
        )
        return TrimBleedBoxes(
            bleedBox = bleedBox,
            trimBox = trimBox,
            safeBox = safeBox,
            bodyBox = bodyBox,
        )
    }

    /** 书脊方位映射：LEFT 页书脊在右，RIGHT 页书脊在左，单页无书脊。 */
    private fun spineSideOf(side: PageSide): PageSide? = when (side) {
        PageSide.LEFT -> PageSide.RIGHT
        PageSide.RIGHT -> PageSide.LEFT
        PageSide.SINGLE -> null
    }

    /**
     * 装饰溢出判定：把云纹 / 边框等页边装饰按所在环带归类，并给出裁切矩形与归一矩形。成品内不裁；
     * 出血环内裁掉环带部分；越出出血框先夹回出血框，超出血部分不保留。绘制归视觉层，本件只出标记与几何。
     *
     * @param candidate 装饰矩形（出血框坐标系，原点同套盒）
     * @param boxes 已求解套盒
     * @return 装饰标记：环带归属、归一矩形、被裁部分矩形（成品内为 null）
     */
    fun inspectDecoration(candidate: RectTrim, boxes: TrimBleedBoxes): DecorationMark {
        if (candidate.isWithin(boxes.trimBox)) {
            return DecorationMark(rect = candidate, zone = OverflowZone.INSIDE_TRIM, cutRect = null)
        }
        val clippedToBleed = candidate.intersection(boxes.bleedBox)
        if (clippedToBleed == null) {
            // 完全在出血框外：无重叠区域可保留，归一矩形退化为出血框左上零面积点。
            return DecorationMark(
                rect = RectTrim(boxes.bleedBox.x, boxes.bleedBox.y, 0f, 0f),
                zone = OverflowZone.BEYOND_BLEED,
                cutRect = null,
            )
        }
        val zone = if (candidate.isWithin(boxes.bleedBox)) {
            OverflowZone.BLEED_RING
        } else {
            OverflowZone.BEYOND_BLEED
        }
        // 待裁段 = 出血框内、成品框外的环带；L 形差集无法由单一矩形精确表达，这里给出
        // 夹回出血框后整段的外接矩形作为待裁标记，成品内可见段由渲染层按成品框扣减。
        val cutRect: RectTrim? = if (clippedToBleed.intersection(boxes.trimBox) == clippedToBleed) {
            null
        } else {
            clippedToBleed
        }
        return DecorationMark(rect = clippedToBleed, zone = zone, cutRect = cutRect)
    }

    /**
     * 安全线判定：批注框 / 页码矩形是否完整落在安全框内。页边批注与页码不得越过安全线，
     * 越线即由上层（W82 批注落位 / 页码排版层）收回重排，本件不替上层挪框。
     */
    fun fitsSafeArea(candidate: RectTrim, boxes: TrimBleedBoxes): Boolean =
        candidate.isWithin(boxes.safeBox)

    /** 安全线夹取：把越出安全框的矩形逐边贴回安全框内，供上层越线兜底参考；是否真夹取重排由上层决定，本件不改写原候选。 */
    fun constrainToSafe(candidate: RectTrim, boxes: TrimBleedBoxes): RectTrim {
        val safe = boxes.safeBox
        val x = candidate.x.coerceIn(safe.x, safe.right - SQUEEZE_EPSILON)
        val y = candidate.y.coerceIn(safe.y, safe.bottom - SQUEEZE_EPSILON)
        val width = candidate.width.coerceAtMost(safe.right - x)
        val height = candidate.height.coerceAtMost(safe.bottom - y)
        return RectTrim(x = x, y = y, width = width.coerceAtLeast(0f), height = height.coerceAtLeast(0f))
    }
}

/** 页型方位：对页左页 / 对页右页 / 单页。书脊在对页两页的相邻侧。 */
enum class PageSide {
    /** 对页左页：翻开后位于左侧，书脊在其右边。 */
    LEFT,

    /** 对页右页：翻开后位于右侧，书脊在其左边。 */
    RIGHT,

    /** 单页：无跨页镜像，装订占位并入左侧白边。 */
    SINGLE,
}

/**
 * 裁切出血规格（不可变纯数据；单位为中性版面单位，与套盒坐标系同系）。
 *
 * @param finishedWidth 成品框宽（切后可见宽，须 > 0）
 * @param finishedHeight 成品框高（切后可见高，须 > 0）
 * @param bleed 出血边宽（四边等量外扩，须 ≥ 0；超比例上限夹取）
 * @param safety 安全边宽（成品框向内缩进，须小于成品宽 / 高的半幅）
 * @param outerMargin 切口侧白边（版心到安全框切口侧的留白，须 ≥ 0）
 * @param gutter 装订侧额外占位（书脊占位；内白边 = outerMargin + gutter，须 ≥ 0）
 * @param topMargin 天头白边（版心上方留白，须 ≥ 0）
 * @param bottomMargin 地脚白边（版心下方留白，须 ≥ 0）
 * @param side 页型：LEFT / RIGHT 触发对页镜像，SINGLE 不镜像
 */
data class TrimBleedSpec(
    val finishedWidth: Float,
    val finishedHeight: Float,
    val bleed: Float,
    val safety: Float,
    val outerMargin: Float,
    val gutter: Float,
    val topMargin: Float,
    val bottomMargin: Float,
    val side: PageSide,
)

/**
 * 版面矩形（不可变纯几何；x 向右、y 向下，原点为出血框左上）。
 *
 * @param x 左边距原点距离
 * @param y 上边距原点距离
 * @param width 宽（须 ≥ 0）
 * @param height 高（须 ≥ 0）
 */
data class RectTrim(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
) {
    /** 右边 x 坐标。 */
    val right: Float get() = x + width

    /** 下边 y 坐标。 */
    val bottom: Float get() = y + height

    /** 是否完整落在另一矩形内（含贴边；贴边按容差判定，不算越线）。 */
    fun isWithin(other: RectTrim): Boolean =
        x >= other.x - PageTrimBleed.SQUEEZE_EPSILON &&
            y >= other.y - PageTrimBleed.SQUEEZE_EPSILON &&
            right <= other.right + PageTrimBleed.SQUEEZE_EPSILON &&
            bottom <= other.bottom + PageTrimBleed.SQUEEZE_EPSILON

    /** 与另一矩形求交；无重叠返回 `null`，不造零面积交矩形兜底。 */
    fun intersection(other: RectTrim): RectTrim? {
        val ix = maxOf(x, other.x)
        val iy = maxOf(y, other.y)
        val iright = minOf(right, other.right)
        val ibottom = minOf(bottom, other.bottom)
        if (ix >= iright - PageTrimBleed.SQUEEZE_EPSILON || iy >= ibottom - PageTrimBleed.SQUEEZE_EPSILON) {
            return null
        }
        return RectTrim(ix, iy, iright - ix, ibottom - iy)
    }
}

/**
 * 三层套盒 + 版心几何（不可变纯数据；由外到内嵌套：出血框 ⊃ 成品框 ⊃ 安全框 ⊃ 版心）。
 *
 * @param bleedBox 出血框：装饰可溢出到此环带，成品裁切时环带部分被裁掉
 * @param trimBox 成品框：切后可见区域，即对外交付的裁切矩形
 * @param safeBox 安全框：批注 / 页码 / 关键文字不得越过的内线
 * @param bodyBox 版心：正文可排区，落在安全框内并扣去四周白边与装订占位
 */
data class TrimBleedBoxes(
    val bleedBox: RectTrim,
    val trimBox: RectTrim,
    val safeBox: RectTrim,
    val bodyBox: RectTrim,
)

/**
 * 装订占位与内外白边口径（不可变纯数据；供对页镜像核对与上层留白回读）。
 *
 * @param spineSide 书脊方位：对页为相邻侧，单页为 `null`
 * @param gutterRequested 申请的书脊占位宽
 * @param gutterApplied 实际落位的书脊占位宽（本件不夹取装订宽，与申请值一致）
 * @param innerWhite 装订侧白边（= 外白边 + 书脊占位）
 * @param outerWhite 切口侧白边
 */
data class GutterInfo(
    val spineSide: PageSide?,
    val gutterRequested: Float,
    val gutterApplied: Float,
    val innerWhite: Float,
    val outerWhite: Float,
)

/** 装饰所在环带：成品内不裁 / 出血环待裁 / 越出出血框先夹回。 */
enum class OverflowZone {
    /** 成品框内：完整保留，不参与裁切。 */
    INSIDE_TRIM,

    /** 出血环内、成品框外：裁切时环带部分被裁掉，成品内段保留。 */
    BLEED_RING,

    /** 越出出血框：先夹回出血框，出血框外部分不保留。 */
    BEYOND_BLEED,
}

/**
 * 装饰溢出标记（不可变纯数据）。
 * @param rect 归一后的装饰矩形；BEYOND_BLEED 时为夹回出血框后的矩形
 * @param zone 所在环带归属
 * @param cutRect 被裁部分矩形（出血环内待裁段外接矩形）；成品框内为 `null`
 */
data class DecorationMark(
    val rect: RectTrim,
    val zone: OverflowZone,
    val cutRect: RectTrim?,
)

/**
 * 裁切出血求解封闭结果四态，互斥，禁 `null` 兜底；每个边界态带可读原因。
 * 实际裁切执行、印刷拼版与装饰绘制归打印 / 视觉层另单，本件只出几何与标记。
 */
sealed class TrimBleedResult {

    /** 单页求解成功：四框与装订口径出齐，未触出血上限。 */
    data class Composed(
        val boxes: TrimBleedBoxes,
        val gutter: GutterInfo,
    ) : TrimBleedResult()

    /**
     * 触顶夹取：出血边申请值超比例上限，已夹取到出血上限；[reason] 说明触顶项，
     * 上层不得把夹取后的出血边解释为申请原值。
     */
    data class Clamped(
        val boxes: TrimBleedBoxes,
        val gutter: GutterInfo,
        val reason: String,
    ) : TrimBleedResult()

    /**
     * 对页镜像：左右页版心按书脊方位翻转；[side] 记录本页页型，[reason] 说明镜像方向。
     * 装订口径随 [gutter] 回读，供跨页对称核对。
     */
    data class Mirrored(
        val boxes: TrimBleedBoxes,
        val side: PageSide,
        val gutter: GutterInfo,
        val reason: String,
    ) : TrimBleedResult()

    /**
     * 数据不足 / 输入非法：成品 ≤ 0、出血为负、安全边超成品、装订宽越界、版心算负、
     * 非有限值；core 不猜默认尺度、不就近截断。
     */
    data class InsufficientData(val reason: String) : TrimBleedResult()
}
