package io.legado.app.core.host.handlebreakblank

import kotlin.math.max
import kotlin.math.min

/**
 * 兜底注记：六种退化输入各返回确定对象，全程禁 null、禁抛异常。
 * 六类：空篓身 / 零篾宽 / 负篓口径 / 参数全 NaN / 极巨超上限 / 极微低于下限。
 * 兜底值取自工艺默认档与上下限，保留原始入参诊断字段在 note 中。
 */

/** 兜底类别：code 与错误码同值，label 为类别名，note 写明处置口径。 */
enum class BlankKind(
    val code: Int,
    val label: String,
    val note: String
) {
    // 正常样本：未触发兜底，原值回显
    OK(0, "正常", "入参在工艺区间内，原样采用"),
    // 空篓身：三项全零，篓身尚未成形，按标准样篓兜底
    EMPTY_BODY(1, "空篓身", "三项全零，回退默认样篓形制"),
    // 零篾宽：口径身高尚可，仅篾宽缺失，篾宽回默认档
    ZERO_STRIP(2, "零篾宽", "篾宽为零，回退默认篾宽"),
    // 负篓口径：口径方向出现负值，口径回默认档，其余项能留则留
    NEG_DIAMETER(3, "负篓口径", "口径为负，回退默认口径"),
    // 全 NaN：三项皆非有限值，整组回退默认档
    ALL_NAN(4, "参数全 NaN", "存在 NaN / 无穷大，整组回退默认"),
    // 极巨：任一项超上限，逐项裁到上限
    OVERSIZE(5, "极巨超限", "超出工艺上限，逐项裁顶"),
    // 极微：任一项为正但低于下限，逐项抬到下限
    TINY(6, "极微不足", "低于工艺下限，逐项抬底")
}

/** 兜底工艺常量：默认档与上下限与形制包口径一致，此处自持一份避免包间交叉依赖。 */
object BlankBound {
    const val DEFAULT_DIAMETER = 300.0
    const val DEFAULT_HEIGHT = 400.0
    const val DEFAULT_STRIP = 5.0
    const val MIN_DIAMETER = 1.0
    const val MAX_DIAMETER = 2000.0
    const val MIN_HEIGHT = 1.0
    const val MAX_HEIGHT = 1500.0
    const val MIN_STRIP = 0.1
    const val MAX_STRIP = 20.0
}

/** 兜底输入：三项工艺量，允许退化值，由 resolver 分流。 */
data class BlankInput(
    val diameter: Double,
    val height: Double,
    val stripWidth: Double
)

/** 兜底输出：确定对象，所有字段非空；recovered 标记是否做过回退。 */
data class BlankResult(
    val kindCode: Int,
    val kindLabel: String,
    // true 表示触发了兜底回退；false 为正常原样采用
    val recovered: Boolean,
    val outDiameter: Double,
    val outHeight: Double,
    val outStripWidth: Double,
    // 被回退的字段个数：0..3，便于盘点本次兜底改动了几处
    val revisedFields: Int,
    // 兜底后二次校验：回退值是否仍越界；理论恒 false，留作防线留痕
    val stillDegraded: Boolean,
    val errorCode: Int,
    val note: String
)

/** 六类分流与兜底核心：纯函数，判定顺序写死，同类输入必得同类结果。 */
object BlankResolver {

    // 单项有限且为正：可作为回显保留的前置条件
    private fun usable(v: Double): Boolean = v.isFinite() && v > 0.0

    // 回退值二次校验：三项都落在各自上下限内才算兜底成功，越界即留痕
    private fun inBounds(d: Double, h: Double, w: Double): Boolean =
        d >= BlankBound.MIN_DIAMETER && d <= BlankBound.MAX_DIAMETER &&
            h >= BlankBound.MIN_HEIGHT && h <= BlankBound.MAX_HEIGHT &&
            w >= BlankBound.MIN_STRIP && w <= BlankBound.MAX_STRIP

    /**
     * 主入口：按固定顺序判定六类退化，再给兜底值。
     * 为什么顺序写死：同类退化输入必得同类结果、结论可复现；非有限值最先拦，避免 NaN / 无穷大污染后续比较。
     */
    fun resolve(input: BlankInput): BlankResult {
        val d = input.diameter
        val h = input.height
        val w = input.stripWidth

        // 第一顺位：任一非有限值（NaN / ±Inf）先拦，避免后续比较运算失真
        if (!d.isFinite() || !h.isFinite() || !w.isFinite()) {
            return BlankResult(
                kindCode = BlankKind.ALL_NAN.code,
                kindLabel = BlankKind.ALL_NAN.label,
                recovered = true,
                outDiameter = BlankBound.DEFAULT_DIAMETER,
                outHeight = BlankBound.DEFAULT_HEIGHT,
                outStripWidth = BlankBound.DEFAULT_STRIP,
                revisedFields = 3,
                stillDegraded = !inBounds(
                    BlankBound.DEFAULT_DIAMETER,
                    BlankBound.DEFAULT_HEIGHT,
                    BlankBound.DEFAULT_STRIP
                ),
                errorCode = BlankKind.ALL_NAN.code,
                note = BlankKind.ALL_NAN.note
            )
        }
        // 第二顺位：三项全零视为空篓身；先于零篾宽判定，避免被分项兜底拆散
        if (d == 0.0 && h == 0.0 && w == 0.0) {
            return BlankResult(
                kindCode = BlankKind.EMPTY_BODY.code,
                kindLabel = BlankKind.EMPTY_BODY.label,
                recovered = true,
                outDiameter = BlankBound.DEFAULT_DIAMETER,
                outHeight = BlankBound.DEFAULT_HEIGHT,
                outStripWidth = BlankBound.DEFAULT_STRIP,
                revisedFields = 3,
                stillDegraded = !inBounds(
                    BlankBound.DEFAULT_DIAMETER,
                    BlankBound.DEFAULT_HEIGHT,
                    BlankBound.DEFAULT_STRIP
                ),
                errorCode = BlankKind.EMPTY_BODY.code,
                note = BlankKind.EMPTY_BODY.note
            )
        }
        // 第三顺位：口径为负；负口径先于宽高兜底，因口径决定整篓形制
        if (d < 0.0) {
            // 宽高若可用则保留，不可用再回默认；口径一律回默认档
            val keepHeight = if (usable(h)) h else BlankBound.DEFAULT_HEIGHT
            val keepStrip = if (usable(w)) w else BlankBound.DEFAULT_STRIP
            // 回退字段数：口径必改一处，宽高不可用时各再改一处
            val revised = 1 + (if (usable(h)) 0 else 1) + (if (usable(w)) 0 else 1)
            return BlankResult(
                kindCode = BlankKind.NEG_DIAMETER.code,
                kindLabel = BlankKind.NEG_DIAMETER.label,
                recovered = true,
                outDiameter = BlankBound.DEFAULT_DIAMETER,
                outHeight = keepHeight,
                outStripWidth = keepStrip,
                revisedFields = revised,
                stillDegraded = !inBounds(BlankBound.DEFAULT_DIAMETER, keepHeight, keepStrip),
                errorCode = BlankKind.NEG_DIAMETER.code,
                note = BlankKind.NEG_DIAMETER.note
            )
        }
        // 第四顺位：篾宽为零（口径身高已为正有限）；仅篾宽回默认
        if (w == 0.0) {
            return BlankResult(
                kindCode = BlankKind.ZERO_STRIP.code,
                kindLabel = BlankKind.ZERO_STRIP.label,
                recovered = true,
                outDiameter = d,
                outHeight = h,
                outStripWidth = BlankBound.DEFAULT_STRIP,
                revisedFields = 1,
                stillDegraded = !inBounds(d, h, BlankBound.DEFAULT_STRIP),
                errorCode = BlankKind.ZERO_STRIP.code,
                note = BlankKind.ZERO_STRIP.note
            )
        }
        // 第五顺位：极巨——任一项超上限，逐项裁到各自上限
        if (d > BlankBound.MAX_DIAMETER || h > BlankBound.MAX_HEIGHT || w > BlankBound.MAX_STRIP) {
            val outD = min(d, BlankBound.MAX_DIAMETER)
            val outH = min(h, BlankBound.MAX_HEIGHT)
            val outW = min(w, BlankBound.MAX_STRIP)
            // 超界字段数：逐项比对原值是否越过各自上限
            val revised = (if (d > BlankBound.MAX_DIAMETER) 1 else 0) +
                (if (h > BlankBound.MAX_HEIGHT) 1 else 0) +
                (if (w > BlankBound.MAX_STRIP) 1 else 0)
            return BlankResult(
                kindCode = BlankKind.OVERSIZE.code,
                kindLabel = BlankKind.OVERSIZE.label,
                recovered = true,
                outDiameter = outD,
                outHeight = outH,
                outStripWidth = outW,
                revisedFields = revised,
                stillDegraded = !inBounds(outD, outH, outW),
                errorCode = BlankKind.OVERSIZE.code,
                note = BlankKind.OVERSIZE.note
            )
        }
        // 第六顺位：极微——为正但低于下限，逐项抬到各自下限
        if (d < BlankBound.MIN_DIAMETER || h < BlankBound.MIN_HEIGHT || w < BlankBound.MIN_STRIP) {
            val outD = max(d, BlankBound.MIN_DIAMETER)
            val outH = max(h, BlankBound.MIN_HEIGHT)
            val outW = max(w, BlankBound.MIN_STRIP)
            // 不足字段数：逐项比对原值是否低于各自下限
            val revised = (if (d < BlankBound.MIN_DIAMETER) 1 else 0) +
                (if (h < BlankBound.MIN_HEIGHT) 1 else 0) +
                (if (w < BlankBound.MIN_STRIP) 1 else 0)
            return BlankResult(
                kindCode = BlankKind.TINY.code,
                kindLabel = BlankKind.TINY.label,
                recovered = true,
                outDiameter = outD,
                outHeight = outH,
                outStripWidth = outW,
                revisedFields = revised,
                stillDegraded = !inBounds(outD, outH, outW),
                errorCode = BlankKind.TINY.code,
                note = BlankKind.TINY.note
            )
        }
        // 正常样本：原值回显，不做任何折算
        return BlankResult(
            kindCode = BlankKind.OK.code,
            kindLabel = BlankKind.OK.label,
            recovered = false,
            outDiameter = d,
            outHeight = h,
            outStripWidth = w,
            revisedFields = 0,
            stillDegraded = !inBounds(d, h, w),
            errorCode = BlankKind.OK.code,
            note = BlankKind.OK.note
        )
    }

    /**
     * 结果一句话摘要：类别标签拼接回退字段数，供日志与界面落字。
     * 为什么汇总成一句：巡检时一眼看出本次兜底改动了几处，不必逐条翻字段。
     */
    fun summarize(result: BlankResult): String =
        "${result.kindLabel}：回退 ${result.revisedFields} 处字段"

    /**
     * 是否需要上游复检：兜底后仍越界即复检，正常与成功兜底都放行。
     * 为什么只认二次校验标记：避免把正常样本和兜底成功条目重复送复检。
     */
    fun needsRecheck(result: BlankResult): Boolean = result.stillDegraded
}
