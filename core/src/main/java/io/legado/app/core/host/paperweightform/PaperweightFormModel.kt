package io.legado.app.core.host.paperweightform

/**
 * 镇纸形制纯计算模型：底面积、高度、石材密度 → 自重、压纸压强、抗风等级、稳心与石种。
 *
 * 为什么越界只落错误码：本层是只读工艺注记，不能因一条坏数据中断整批清点；
 * 故非法入参在模型内收口为确定结论，不抛异常、不除零。
 * 适用条件：面积单位平方毫米，高度单位毫米，密度单位克每立方厘米；纯 JVM，无平台依赖。
 */

/** 形制归因枚举：READY 形制成立；AREA_INVALID 底面积越界；HEIGHT_INVALID 高度越界；
 *  DENSITY_INVALID 密度越界；NAN_INPUT 含非数值；ZERO_AREA 有效受压面积为零；INVALID 兜底非法。 */
enum class PaperweightFormReason {
    READY,
    AREA_INVALID,
    HEIGHT_INVALID,
    DENSITY_INVALID,
    NAN_INPUT,
    ZERO_AREA,
    INVALID,
}

/** 石种归因枚举：按密度带归类，仅作工艺注记，不替代岩矿鉴定。 */
enum class StoneFamily(val labelKey: String) {
    SANDSTONE("paperweight.family.sandstone"),
    BLUESTONE("paperweight.family.bluestone"),
    MARBLE("paperweight.family.marble"),
    WHITE_STONE("paperweight.family.white"),
    UNKNOWN("paperweight.family.unknown"),
}

/** 形制输入边界与当量常数：面积 200–20000 平方毫米；高度 8–120 毫米；密度 1.8–3.2 克每立方厘米。 */
object PaperweightFormBounds {
    /** 最小底面积（平方毫米）：小于此值压不住半张书页，形不成有效镇纸。 */
    const val MIN_AREA_MM2 = 200.0
    /** 最大底面积（平方毫米）：超过此值单件石料开料与打磨均不经济。 */
    const val MAX_AREA_MM2 = 20000.0
    /** 最小高度（毫米）：薄于此值石料易脆断，压纸时边角先崩。 */
    const val MIN_HEIGHT_MM = 8.0
    /** 最大高度（毫米）：高于此值重心上移，镇纸易滑移翻倒。 */
    const val MAX_HEIGHT_MM = 120.0
    /** 石材密度下限（克每立方厘米）：低于此值已属浮石类，不做压纸石料。 */
    const val MIN_DENSITY = 1.8
    /** 石材密度上限（克每立方厘米）：常见致密石材不超过此值，超出视为登记错误。 */
    const val MAX_DENSITY = 3.2
    /** 重力加速度（米每二次方秒）：压强折算用标准常量，不取本地气象修正。 */
    const val GRAVITY = 9.81
    /** 平方毫米折平方米系数：1 平方米 = 100 万平方毫米。 */
    const val MM2_PER_M2 = 1_000_000.0
    /** 立方毫米折立方厘米系数：1 立方厘米 = 1000 立方毫米。 */
    const val MM3_PER_CM3 = 1_000.0
    /** 克折千克系数：压强按国际单位制，质量须先换成千克。 */
    const val G_PER_KG = 1_000.0
    /** 抗风一档上限（帕）：低于此压强仅能防室内气流掀动内页。 */
    const val RANK1_MAX_PA = 5.0
    /** 抗风二档上限（帕）：此区间可压住普通开窗微风。 */
    const val RANK2_MAX_PA = 15.0
    /** 抗风三档上限（帕）：此区间可防穿堂风。 */
    const val RANK3_MAX_PA = 30.0
    /** 抗风四档上限（帕）：此区间可防桌面侧风掀页。 */
    const val RANK4_MAX_PA = 60.0
    /** 砂岩密度带上限（克每立方厘米）：低于此值质地偏松，宜做小件摆件。 */
    const val FAMILY_BLUESTONE_MIN = 2.2
    /** 大理石密度带下限（克每立方厘米）：青石与大理石以密度 2.6 为界。 */
    const val FAMILY_MARBLE_MIN = 2.6
    /** 致密白石密度带下限（克每立方厘米）：高于此值视为汉白玉类致密石料。 */
    const val FAMILY_WHITE_MIN = 2.85
    /** 稳心高宽比上限：高除以根号面积不超过此值，重心不致上移翻倒。 */
    const val MAX_SLENDERNESS = 0.35
}

/**
 * 形制结论（不可变；数值字段均有确定默认值，禁止 null 兜底）。
 *
 * @property reason 归因码；@property resolved 形制是否成立可落案；
 * @property messageKey 提示文案键；@property adviceKey 处置建议键；
 * @property areaMm2 底面积；@property heightMm 高度；@property density 石材密度；
 * @property volumeCm3 石坯体积；@property weightG 自重；@property pressurePa 压纸压强；
 * @property windRank 抗风等级 1–5；@property family 石种归因；
 * @property slenderness 高宽比；@property stable 重心是否稳当；@property marginPa 距上一档压强余量。
 */
data class PaperweightFormResult(
    val reason: PaperweightFormReason = PaperweightFormReason.INVALID,
    val resolved: Boolean = false,
    val messageKey: String = "",
    val adviceKey: String = "",
    val areaMm2: Double = 0.0,
    val heightMm: Double = 0.0,
    val density: Double = 0.0,
    val volumeCm3: Double = 0.0,
    val weightG: Double = 0.0,
    val pressurePa: Double = 0.0,
    val windRank: Int = 0,
    val family: StoneFamily = StoneFamily.UNKNOWN,
    val slenderness: Double = 0.0,
    val stable: Boolean = false,
    val marginPa: Double = 0.0,
)

/** 纯计算模型：无状态、不读系统钟、不做 IO，便于逐条对照单测。 */
object PaperweightFormModel {

    /** 先判非数值：NaN 与任何区间比较恒假，必须最先收口，避免漏进后续判定。 */
    fun hasNaN(areaMm2: Double, heightMm: Double, density: Double): Boolean =
        areaMm2.isNaN() || heightMm.isNaN() || density.isNaN()

    /** 石坯体积（立方厘米）= 底面积 × 高度 ÷ 1000；长宽高同为毫米，乘积先得立方毫米再折算。 */
    fun volumeCm3(areaMm2: Double, heightMm: Double): Double =
        areaMm2 * heightMm / PaperweightFormBounds.MM3_PER_CM3

    /** 自重（克）= 体积 × 密度；密度为每立方厘米克数，乘积直接得克，不再二次折算。 */
    fun weightG(volumeCm3: Double, density: Double): Double =
        volumeCm3 * density

    /** 压纸压强（帕）= 自重折千克 × 重力加速度 ÷ 受压面积折平方米；面积为零时返回零，禁除零。 */
    fun pressurePa(weightG: Double, areaMm2: Double): Double {
        if (areaMm2 <= 0.0) return 0.0
        val massKg = weightG / PaperweightFormBounds.G_PER_KG
        val areaM2 = areaMm2 / PaperweightFormBounds.MM2_PER_M2
        return massKg * PaperweightFormBounds.GRAVITY / areaM2
    }

    /**
     * 抗风等级按压强分五档；边界值归高阶——达到该档下限即计入该档。
     * 理由：抗风评级偏保守，临界值按已具备该档能力计，避免把刚够格的镇纸低估一档。
     * 适用条件：压强为非负实数；非法压强在主判定前已收口，这里只做分档。
     */
    fun windRank(pressurePa: Double): Int = when {
        pressurePa < PaperweightFormBounds.RANK1_MAX_PA -> 1
        pressurePa < PaperweightFormBounds.RANK2_MAX_PA -> 2
        pressurePa < PaperweightFormBounds.RANK3_MAX_PA -> 3
        pressurePa < PaperweightFormBounds.RANK4_MAX_PA -> 4
        else -> 5
    }

    /** 距上一档压强余量：取当前档上限与现压强之差；已到五档则余量记零，不再外推六档。 */
    fun marginToNextRank(pressurePa: Double, rank: Int): Double {
        val ceiling = when (rank) {
            1 -> PaperweightFormBounds.RANK1_MAX_PA
            2 -> PaperweightFormBounds.RANK2_MAX_PA
            3 -> PaperweightFormBounds.RANK3_MAX_PA
            4 -> PaperweightFormBounds.RANK4_MAX_PA
            else -> return 0.0
        }
        return ceiling - pressurePa
    }

    /** 石种按密度带归类：密度带为经验区间，跨带时从紧归入更致密一档，避免疏松石料被高估。 */
    fun stoneFamily(density: Double): StoneFamily = when {
        density < PaperweightFormBounds.FAMILY_BLUESTONE_MIN -> StoneFamily.SANDSTONE
        density < PaperweightFormBounds.FAMILY_MARBLE_MIN -> StoneFamily.BLUESTONE
        density < PaperweightFormBounds.FAMILY_WHITE_MIN -> StoneFamily.MARBLE
        else -> StoneFamily.WHITE_STONE
    }

    /** 高宽比 = 高度 ÷ 根号底面积；面积非正返回零，禁对非正面积开方除零。 */
    fun slenderness(areaMm2: Double, heightMm: Double): Double {
        if (areaMm2 <= 0.0) return 0.0
        return heightMm / Math.sqrt(areaMm2)
    }

    /** 稳心判定：高宽比不超上限即视为稳当；细高料重心偏上，压纸时易滑移翻倒。 */
    fun isStable(slenderness: Double): Boolean =
        slenderness in 0.0..PaperweightFormBounds.MAX_SLENDERNESS

    /** 主判定：按 NaN → 面积 → 高度 → 密度 → 面积为零 的顺序收口，首个非法即定码。 */
    fun compute(areaMm2: Double, heightMm: Double, density: Double): PaperweightFormResult {
        if (hasNaN(areaMm2, heightMm, density)) {
            return PaperweightFormResult(
                reason = PaperweightFormReason.NAN_INPUT,
                messageKey = "paperweight.form.nan",
                adviceKey = "paperweight.form.advice.nan",
            )
        }
        if (areaMm2 < PaperweightFormBounds.MIN_AREA_MM2 || areaMm2 > PaperweightFormBounds.MAX_AREA_MM2) {
            return PaperweightFormResult(
                reason = PaperweightFormReason.AREA_INVALID,
                areaMm2 = areaMm2,
                heightMm = heightMm,
                density = density,
                messageKey = "paperweight.form.area.invalid",
                adviceKey = "paperweight.form.advice.area",
            )
        }
        if (heightMm < PaperweightFormBounds.MIN_HEIGHT_MM || heightMm > PaperweightFormBounds.MAX_HEIGHT_MM) {
            return PaperweightFormResult(
                reason = PaperweightFormReason.HEIGHT_INVALID,
                areaMm2 = areaMm2,
                heightMm = heightMm,
                density = density,
                messageKey = "paperweight.form.height.invalid",
                adviceKey = "paperweight.form.advice.height",
            )
        }
        if (density < PaperweightFormBounds.MIN_DENSITY || density > PaperweightFormBounds.MAX_DENSITY) {
            return PaperweightFormResult(
                reason = PaperweightFormReason.DENSITY_INVALID,
                areaMm2 = areaMm2,
                heightMm = heightMm,
                density = density,
                messageKey = "paperweight.form.density.invalid",
                adviceKey = "paperweight.form.advice.density",
            )
        }
        if (areaMm2 <= 0.0) {
            return PaperweightFormResult(
                reason = PaperweightFormReason.ZERO_AREA,
                areaMm2 = areaMm2,
                heightMm = heightMm,
                density = density,
                messageKey = "paperweight.form.area.zero",
                adviceKey = "paperweight.form.advice.area",
            )
        }
        val volume = volumeCm3(areaMm2, heightMm)
        val mass = weightG(volume, density)
        val pressure = pressurePa(mass, areaMm2)
        val rank = windRank(pressure)
        val slender = slenderness(areaMm2, heightMm)
        return PaperweightFormResult(
            reason = PaperweightFormReason.READY,
            resolved = true,
            messageKey = "paperweight.form.ready",
            adviceKey = "paperweight.form.advice.ready",
            areaMm2 = areaMm2,
            heightMm = heightMm,
            density = density,
            volumeCm3 = volume,
            weightG = mass,
            pressurePa = pressure,
            windRank = rank,
            family = stoneFamily(density),
            slenderness = slender,
            stable = isStable(slender),
            marginPa = marginToNextRank(pressure, rank),
        )
    }
}
