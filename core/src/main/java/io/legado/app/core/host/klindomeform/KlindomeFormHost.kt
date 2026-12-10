package io.legado.app.core.host.klindomeform

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min

// 宿主层：只做校验与几何计算，输出 Model 里的四态状态，不持有可变时钟、不读系统时间。
// 为什么纯函数：同一入参两次求值必须得到同值快照，测试可直接断言幂等。

/** 最小砌筑下限：低于此值视为图纸未标尺寸，不进入几何计算。 */
private const val MIN_DIM: Double = 1.0

/** 工程上限：超过此值视为失真量级，避免平方项把指数冲成 Inf。 */
private const val MAX_DIM: Double = 100000.0

/** 单件基准占位容积：容坯量折算成坯件基准数时的除数，无量纲。 */
private const val BASE_UNIT_VOLUME: Double = 1.0

/** 应力归一参考：推力线指数除以该参考值，使常见窑型落在个位到十位区间。 */
private const val STRESS_REFERENCE: Double = 100.0

/** 应力余量归一除数：应力指数除该值后与 1 比较，得安全余量。 */
private const val STRESS_MARGIN_SCALE: Double = 4.0

/** 单件层厚基准：排布层数按总净高除该基准估算，单位与窑体尺寸一致。 */
private const val LAYER_THICKNESS: Double = 2.0

/** 火道占用比例：窑室容积里留出火道与垛隙的一成半，余下方可装坯。 */
private const val FLUE_RATIO: Double = 0.15

/** 单件底占位基准：垛位估算用的单件占地，单位与窑体尺寸一致。 */
private const val STAND_UNIT: Double = 4.0

/** 理想拱跨比：拱高达到宽的一半记陡拱，四分之一到一半记缓拱，以下记浅拱。 */
private const val IDEAL_RISE: Double = 0.5

/** 拱深下限比：拱高低于宽的四分之一记为浅拱，提示比例失衡。 */
private const val SHALLOW_ARCH_RATIO: Double = 0.25

/** 长宽失衡阈值比：长/宽超出三倍或不足三分之一记为狭长。 */
private const val LENGTH_BALANCE_RATIO: Double = 3.0

/** 容坯宽裕档基准数下限：高于此值排布留有余量。 */
private const val SPACIOUS_UNITS: Double = 100.0

/** 容坯适中档基准数下限：高于此值为适中，否则局促。 */
private const val ADEQUATE_UNITS: Double = 40.0

/** 均匀度均衡档分数线。 */
private const val UNIFORM_BALANCED: Double = 80.0

/** 均匀度一般档分数线。 */
private const val UNIFORM_FAIR: Double = 50.0

/** 应力安全档上限：指数低于此值记安全。 */
private const val STRESS_SAFE: Double = 1.0

/** 应力观察档上限：低于此值记观察，否则偏险。 */
private const val STRESS_WATCH: Double = 3.0

/** 高瘦门槛：高跨比 ≥ 此值判高瘦。 */
private const val TALL_HEIGHT_SPAN_RATIO: Double = 1.2

/** 方整下限：高跨比 ≥ 此值且低于高瘦门槛判方整。 */
private const val SQUARE_HEIGHT_SPAN_RATIO: Double = 0.7

/** 窑体几何宿主：入口收 Spec，出口回 sealed 状态。 */
class KlindomeFormHost {

    /** 便捷重载：直接传三个数，内部封装成 Spec，调用方少一层构造。 */
    fun evaluate(length: Double, width: Double, arch: Double): KlindomeFormState {
        return evaluate(KlindomeFormSpec(length, width, arch))
    }

    /**
     * 主入口：先校空态，再按 长→宽→拱 的顺序拦非法值，最后才做几何派生。
     * 校验顺序写死：靠前的问题先命中，避免 NaN 参与乘法把错误码冲掉。
     */
    fun evaluate(spec: KlindomeFormSpec): KlindomeFormState {
        val l = spec.length
        val w = spec.width
        val h = spec.arch

        // 空态判据：三尺寸全为零视为未成形，而不是非法值。
        if (l == 0.0 && w == 0.0 && h == 0.0) {
            return KlindomeFormState.Empty
        }

        // 有限性检查：NaN 与 ±∞ 都不能进乘除，逐项回传对应错误码。
        if (!l.isFinite()) {
            return KlindomeFormState.Failed(KlindomeFormCode.BAD_LENGTH, "长不是有限数值")
        }
        if (!w.isFinite()) {
            return KlindomeFormState.Failed(KlindomeFormCode.BAD_WIDTH, "宽不是有限数值")
        }
        if (!h.isFinite()) {
            return KlindomeFormState.Failed(KlindomeFormCode.BAD_ARCH, "拱高不是有限数值")
        }

        // 非正检查：尺寸必须大于零，零与负都在此拦掉。
        if (l <= 0.0) {
            return KlindomeFormState.Failed(KlindomeFormCode.BAD_LENGTH, "长必须为正")
        }
        if (w <= 0.0) {
            return KlindomeFormState.Failed(KlindomeFormCode.BAD_WIDTH, "宽必须为正")
        }
        if (h <= 0.0) {
            return KlindomeFormState.Failed(KlindomeFormCode.BAD_ARCH, "拱高必须为正")
        }

        // 极小检查：低于砌筑下限归 TINY，提示补尺寸而不是硬算。
        if (l < MIN_DIM || w < MIN_DIM || h < MIN_DIM) {
            return KlindomeFormState.Failed(KlindomeFormCode.TINY, "任一尺寸低于最小下限")
        }

        // 超上限检查：越过工程上限归 OVERSIZE，保护后续平方与除法不溢出。
        if (l > MAX_DIM || w > MAX_DIM || h > MAX_DIM) {
            return KlindomeFormState.Failed(KlindomeFormCode.OVERSIZE, "任一尺寸超过工程上限")
        }

        val stats = compute(l, w, h)
        val note = ratioNote(l, w, h)
        if (note.isEmpty()) {
            return KlindomeFormState.Ready(stats)
        }
        // 可算但失衡：降级状态仍带完整快照，调用方按提示复核比例即可。
        return KlindomeFormState.Degraded(stats, note)
    }

    /**
     * 几何派生：直墙段取半宽，拱顶按半椭圆截面估算。
     * 适用条件：传统柴窑/方窑的拱跨与直墙同量级；异形窑需外部另算。
     */
    private fun compute(l: Double, w: Double, h: Double): KlindomeFormStats {
        // 直墙高度：取半宽，理由是这类窑型直墙通常砌到拱脚，与半跨同高。
        val wallHeight = w / 2.0

        // 拱顶截面：半椭圆面积 π·a·b/2，半轴 a=w/2、b=h，化简为 π·w·h/4。
        val archArea = PI * w * h / 4.0

        // 窑室容积：直墙长方体截面 w·wallHeight，加拱顶截面，再乘长。
        val chamberVolume = l * (wallHeight * w + archArea)

        // 窑室总净高：直墙加拱高，供竖向排布层数对照。
        val chamberHeight = wallHeight + h

        // 窑底占地：长乘宽，形状系数以此为分母。
        val footprint = l * w

        // 净容坯容积：扣掉火道与垛隙比例，剩余部分才折算坯件基准数。
        val netCapacity = chamberVolume * (1.0 - FLUE_RATIO)

        // 容坯基准数：净容积除以单件占位基准，调用方可按坯件尺寸再缩放。
        val capacityUnits = netCapacity / BASE_UNIT_VOLUME

        // 排布层数：总净高除单件层厚基准；不足一层记零头，不向上取整避免虚高。
        val rackLayers = chamberHeight / LAYER_THICKNESS

        // 形状系数：容积除以底面积，等效平均高度，偏高说明窑瘦长、偏低说明扁宽。
        val shapeFactor = chamberVolume / footprint

        // 拱脚水平推力分量：简支拱近似跨方比八倍拱高，供拱脚砌筑复核。
        val thrustFoot = w * w / (8.0 * h)

        // 窑底周长：长方截面放线用，直墙砌筑沿此周长排布。
        val perimeter = 2.0 * (l + w)

        // 可垛位估算：底面积除单件底占位基准，只作排垛粗口径。
        val rackStands = footprint / STAND_UNIT

        // 沿长、沿宽两个方向分别估算垛位，排垛时先定列数再定排数。
        val standsPerRow = l / STAND_UNIT
        val rowCount = w / STAND_UNIT

        // 拱高适配：按拱跨比分三档评语，不拦截只提示拱型陡缓。
        val archFit = archFitLabel(h / w)

        // 高跨比：总净高对宽，供窑型高瘦扁宽对照；宽已为正不除零。
        val heightSpanRatio = chamberHeight / w

        // 单垛坯数：容坯基准数除以垛位估算，垛位为正（底面积与单件基准均为正）。
        val capacityPerStand = if (rackStands > 0.0) capacityUnits / rackStands else 0.0

        // 拱顶体量占比：拱顶截面除以底面积，衡量拱顶在整窑里的分量。
        val draftRatio = if (footprint > 0.0) archArea / footprint else 0.0

        // 窑型分级：按高跨比三档，阈值与形状评语同一套高瘦扁宽口径。
        val shapeTier = shapeTier(heightSpanRatio)

        // 长宽比：宽已校验为正，可安全相除。
        val aspectRatio = l / w

        // 拱跨比与墙跨比：拱高、直墙分别对宽取比，供比例复核。
        val riseSpanRatio = h / w
        val wallSpanRatio = wallHeight / w

        // 拱顶弧线：半椭圆周长粗估 π/2·(a+b)，a=w/2、b=h；只做内面用料估算。
        val archCurve = PI / 2.0 * (w / 2.0 + h)

        // 内表面积：两面长墙 + 两面山墙 + 拱顶内面，直墙部分按高乘边长按估。
        val innerSurfaceArea = 2.0 * l * wallHeight + 2.0 * w * wallHeight + l * archCurve

        // 升温均匀度：六成看长宽均衡，四成看拱深，封顶 100。
        val balanceLw = 1.0 - min(1.0, abs(aspectRatio - 1.0) / 2.0)
        val archDepth = min(1.0, h / w)
        val uniformity = 100.0 * (0.6 * balanceLw + 0.4 * archDepth)

        // 拱顶应力指数：推力线近似跨方比拱高，再除参考值归一；拱高已为正不除零。
        val stressIndex = w * w / (h * STRESS_REFERENCE)

        // 应力余量：1 减归一应力，负值表示已越过观察线，仅作提示不拦算。
        val stressMargin = 1.0 - stressIndex / STRESS_MARGIN_SCALE

        return KlindomeFormStats(
            code = KlindomeFormCode.READY,
            length = l,
            width = w,
            arch = h,
            wallHeight = wallHeight,
            chamberHeight = chamberHeight,
            footprint = footprint,
            archArea = archArea,
            chamberVolume = chamberVolume,
            netCapacity = netCapacity,
            capacityUnits = capacityUnits,
            rackLayers = rackLayers,
            shapeFactor = shapeFactor,
            thrustFoot = thrustFoot,
            perimeter = perimeter,
            rackStands = rackStands,
            archFit = archFit,
            heightSpanRatio = heightSpanRatio,
            capacityPerStand = capacityPerStand,
            draftRatio = draftRatio,
            shapeTier = shapeTier,
            standsPerRow = standsPerRow,
            rowCount = rowCount,
            aspectRatio = aspectRatio,
            riseSpanRatio = riseSpanRatio,
            wallSpanRatio = wallSpanRatio,
            innerSurfaceArea = innerSurfaceArea,
            archCurveLength = archCurve,
            uniformity = uniformity,
            uniformityTier = uniformityTier(uniformity),
            stressIndex = stressIndex,
            stressMargin = stressMargin,
            stressTier = stressTier(stressIndex),
            capacityTier = capacityTier(capacityUnits),
            ratioNote = ""
        )
    }

    /** 均匀度分级：按分数线三档，分数线写死在常量里。 */
    private fun uniformityTier(score: Double): KlindomeUniformityTier = when {
        score >= UNIFORM_BALANCED -> KlindomeUniformityTier.BALANCED
        score >= UNIFORM_FAIR -> KlindomeUniformityTier.FAIR
        else -> KlindomeUniformityTier.UNEVEN
    }

    /** 应力分级：按指数上下限三档，越低越稳。 */
    private fun stressTier(index: Double): KlindomeStressTier = when {
        index <= STRESS_SAFE -> KlindomeStressTier.SAFE
        index <= STRESS_WATCH -> KlindomeStressTier.WATCH
        else -> KlindomeStressTier.RISK
    }

    /** 拱型评语：拱跨比对照理想值分陡 / 缓 / 浅三档，浅拱另在失衡提示里点名。 */
    private fun archFitLabel(riseSpan: Double): String = when {
        riseSpan >= IDEAL_RISE -> "陡拱"
        riseSpan >= SHALLOW_ARCH_RATIO -> "缓拱"
        else -> "浅拱"
    }

    /** 窑型分级：高跨比 1.2 以上高瘦，0.7 以下扁宽，其间方整。 */
    private fun shapeTier(heightSpan: Double): KlindomeShapeTier = when {
        heightSpan >= TALL_HEIGHT_SPAN_RATIO -> KlindomeShapeTier.TALL
        heightSpan >= SQUARE_HEIGHT_SPAN_RATIO -> KlindomeShapeTier.SQUARE
        else -> KlindomeShapeTier.FLAT
    }

    /** 容坯分级：按基准数三档，只反映排布余量，不决定能否装窑。 */
    private fun capacityTier(units: Double): KlindomeCapacityTier = when {
        units >= SPACIOUS_UNITS -> KlindomeCapacityTier.SPACIOUS
        units >= ADEQUATE_UNITS -> KlindomeCapacityTier.ADEQUATE
        else -> KlindomeCapacityTier.CRAMP
    }

    /** 比例失衡说明：先查浅拱，再查狭长，两条都命中时拼接成一句。 */
    private fun ratioNote(l: Double, w: Double, h: Double): String {
        val parts = mutableListOf<String>()
        if (h < w * SHALLOW_ARCH_RATIO) {
            parts.add("拱高偏浅，拱顶推力偏大")
        }
        val ratio = l / w
        if (ratio > LENGTH_BALANCE_RATIO || ratio < 1.0 / LENGTH_BALANCE_RATIO) {
            parts.add("长宽比失衡，窑室狭长")
        }
        return parts.joinToString("；")
    }
}
