package io.legado.app.core.host.brushwasherform

import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.isFinite

/**
 * 笔洗形制计算宿主：口径 / 洗深 / 腹径 → 容水量、洗口内缘坡度、可容笔支数。
 * 设计原则：任何非法入参都返回错误码确定对象，禁止抛异常、禁止除零；
 * 校验按“先浮点可信 → 再正负 → 再量程 → 再几何关系”的顺序短路，靠前的错误优先上报。
 */
object BrushWasherHost {

    /** 合法形制的兜底空注记；非法分支统一复用，保证字段类型与默认值一致。 */
    private fun fallback(
        mouth: Double,
        depth: Double,
        belly: Double,
        code: WasherErrorCode,
        note: String
    ): BrushWasherForm = BrushWasherForm(
        mouthDiameterCm = mouth,
        depthCm = depth,
        bellyDiameterCm = belly,
        capacityMl = 0.0,
        rimSlope = 0.0,
        brushCount = 0,
        sizeTier = WasherSizeTier.MEDIUM,
        bellyAllowanceCm = belly - mouth,
        errorCode = code,
        note = note
    )

    /** 浮点可信校验：NaN 与正负无穷都不参与几何运算，避免体积出现 NaN 或溢出。 */
    private fun anyNonFinite(mouth: Double, depth: Double, belly: Double): Boolean =
        !mouth.isFinite() || !depth.isFinite() || !belly.isFinite()

    /** 量程校验：三向尺寸各自对照上下限，越界即 OUT_OF_RANGE。 */
    private fun outOfRange(mouth: Double, depth: Double, belly: Double): Boolean =
        mouth < WasherSpec.MOUTH_MIN || mouth > WasherSpec.MOUTH_MAX ||
            depth < WasherSpec.DEPTH_MIN || depth > WasherSpec.DEPTH_MAX ||
            belly < WasherSpec.BELLY_MIN || belly > WasherSpec.BELLY_MAX

    /** 口径分级：阈值取自 WasherSpec，分级只做注记，不改变体积计算。 */
    private fun tierOf(mouth: Double): WasherSizeTier = when {
        mouth < WasherSpec.SMALL_MOUTH -> WasherSizeTier.SMALL
        mouth > WasherSpec.LARGE_MOUTH -> WasherSizeTier.LARGE
        else -> WasherSizeTier.MEDIUM
    }

    /**
     * 形制主入口。
     * 容水量按圆台体积公式 V = π·h/12·(D口² + D口·D腹 + D腹²) 估算：
     * 笔洗口小腹阔，圆台比直圆柱更贴合真实器壁，三径均为直径故系数取 1/12。
     * 内缘坡度 = (D腹 − D口) / (2·h)：腹部相对洗口每下沉一厘米的径向扩张量，
     * 正值表示鼓腹外敞，负值表示敛口（本模型判定敛口为非法关系）。
     */
    fun evaluate(mouth: Double, depth: Double, belly: Double): BrushWasherForm {
        if (anyNonFinite(mouth, depth, belly)) {
            return fallback(mouth, depth, belly, WasherErrorCode.NON_FINITE,
                "入参含 NaN 或无穷大，浮点不可信，未做体积运算")
        }
        if (depth <= 0.0) {
            return fallback(mouth, depth, belly, WasherErrorCode.INVALID_DEPTH,
                "洗深非正：深度为零会导致除零，负深度无几何意义")
        }
        if (mouth <= 0.0) {
            return fallback(mouth, depth, belly, WasherErrorCode.INVALID_MOUTH,
                "口径非正：洗口没有可测量的开口，无法成器")
        }
        if (belly <= 0.0) {
            return fallback(mouth, depth, belly, WasherErrorCode.INVALID_BELLY,
                "腹径非正：腹部是最大截面，非正无几何意义")
        }
        if (outOfRange(mouth, depth, belly)) {
            return fallback(mouth, depth, belly, WasherErrorCode.OUT_OF_RANGE,
                "尺寸超出笔洗工艺可烧量程，归入本注记模型的适用范围之外")
        }
        if (belly < mouth) {
            return fallback(mouth, depth, belly, WasherErrorCode.INVALID_RELATION,
                "腹径窄于口径：笔洗为鼓腹器，腹部须不小于洗口")
        }

        val mouthSq = mouth * mouth
        val bellySq = belly * belly
        val cross = mouth * belly
        // 圆台体积：三径均为直径，半径平方展开后公因子 π/12 提取到式首。
        val capacity = PI * depth / 12.0 * (mouthSq + cross + bellySq)

        // 坡度分子为半径差，故腹径减口径后再除以 2；深度已在上文排除零值，此处不除零。
        val slope = (belly - mouth) / (2.0 * depth)

        // 可容笔支数向下取整；余量水不足以多容一支，故不四舍五入；下限兜底为零。
        val rawCount = floor(capacity / WasherSpec.BRUSH_ALLOWANCE_ML)
        val brushCount = if (rawCount < 0.0) 0 else rawCount.toInt()

        val allowance = belly - mouth
        val tier = tierOf(mouth)

        val note = when (tier) {
            WasherSizeTier.SMALL -> "小洗形制：口浅腹敛，宜单支小楷笔浸润沥水"
            WasherSizeTier.MEDIUM -> "中洗形制：口径与腹阔适中，日常洗笔最常用"
            WasherSizeTier.LARGE -> "大洗形制：腹阔可并置多笔，蓄水量充裕"
        }
        return BrushWasherForm(
            mouthDiameterCm = mouth,
            depthCm = depth,
            bellyDiameterCm = belly,
            capacityMl = capacity,
            rimSlope = slope,
            brushCount = brushCount,
            sizeTier = tier,
            bellyAllowanceCm = allowance,
            errorCode = WasherErrorCode.OK,
            note = note
        )
    }

    /** 批量形制注记：逐条独立判定，单条非法不影响其余条目。 */
    fun evaluateAll(inputs: List<Triple<Double, Double, Double>>): List<BrushWasherForm> =
        inputs.map { (mouth, depth, belly) -> evaluate(mouth, depth, belly) }

    /** 形制是否可用于后续排序与统计；只有 OK 条目参与容水量聚合。 */
    fun isUsable(form: BrushWasherForm): Boolean = form.errorCode == WasherErrorCode.OK

    /**
     * 形制稳定指数：腹径余量除以洗深。
     * 含义：器壁每下沉一厘米向外敞开多少；指数越大鼓腹越甚。深度非正时回退 0，避免除零。
     */
    fun stabilityIndex(form: BrushWasherForm): Double {
        if (form.depthCm <= 0.0) return 0.0
        return form.bellyAllowanceCm / form.depthCm
    }

    /**
     * 口径侧可并置笔数：腹径除以单笔占用宽度后取整，与容水笔数互为旁证。
     * 腹径非正回退 0；结果不为负，避免非法尺寸产生负笔数。
     */
    fun brushesByBelly(form: BrushWasherForm): Int {
        if (form.bellyDiameterCm <= 0.0) return 0
        val raw = (form.bellyDiameterCm / WasherSpec.PER_BRUSH_DIAMETER).toInt()
        return raw.coerceAtLeast(0)
    }

    /**
     * 圆筒对照偏差：圆台估算容量与同口径直圆柱估算之差。
     * 差值越大说明腹部外敞对蓄水的贡献越高；非法形制返回 0 留痕。
     */
    fun bulgeDelta(form: BrushWasherForm): Double {
        if (!isUsable(form)) return 0.0
        val cylinder = PI * form.mouthDiameterCm * form.mouthDiameterCm / 4.0 * form.depthCm
        return form.capacityMl - cylinder
    }
}
