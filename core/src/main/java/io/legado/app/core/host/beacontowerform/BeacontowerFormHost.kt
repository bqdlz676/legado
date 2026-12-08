package io.legado.app.core.host.beacontowerform

import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * 墩台—举烽阶—可视距离测算 Host。
 * 适用条件：纯函数、无平台依赖；任何越界输入都返回错误码对象，不抛异常、不给 null。
 * 职责边界：本类只做单点测算，批量统计归 BeaconFormStats。
 */
object BeaconFormHost {

    /** 基准燃速：每千克燃料可燃 1.25 分钟（即 0.8 kg/min），取旧式烽燧柴草堆烧经验值。 */
    private const val BURN_RATE_KG_PER_MIN = 0.8

    /** 几何视距系数 3.57：由 d = √(2Rh) 折算（R≈6371 km，h 以米代入）所得 km/√m 系数。 */
    private const val VIEW_COEF = 3.57

    /** 天气衰减下限：天气系数为 0 时仍保留五成半几何视距，避免烟尘天直接归零失真。 */
    private const val WEATHER_FLOOR = 0.55

    /** 烟柱高度封顶 120 米：极巨燃料下防止平方根式算出离谱高度，超出按封顶计。 */
    private const val PLUME_CAP_M = 120.0

    /**
     * 主入口：先做合法性闸门，再分项测算。
     * 校验顺序为什么先查 NaN：NaN 参与大小比较恒为 false，若先比负值会漏判，单列错误码 4。
     */
    fun evaluate(input: BeaconFormInput): BeaconFormResult {
        if (!input.height.isFinite() || !input.fuel.isFinite() || !input.weather.isFinite()) {
            return BeaconFormResult(
                BeaconFormCode.HAS_NAN, 0.0, 0.0, 0.0, "参数含 NaN 或无穷，拒绝测算"
            )
        }
        if (input.height < 0.0) {
            return BeaconFormResult(
                BeaconFormCode.BAD_HEIGHT, 0.0, 0.0, 0.0, "墩台高度不能为负"
            )
        }
        if (input.fuel < 0.0) {
            return BeaconFormResult(
                BeaconFormCode.BAD_FUEL, 0.0, 0.0, 0.0, "燃料量不能为负"
            )
        }
        if (input.weather < 0.0 || input.weather > 1.0) {
            return BeaconFormResult(
                BeaconFormCode.BAD_WEATHER, 0.0, 0.0, 0.0, "天气系数须在 0~1 之间"
            )
        }
        val view = viewDistance(input.height, input.weather)
        val burn = burnMinutes(input.fuel, input.weather)
        val plume = plumeHeight(input.fuel, input.weather)
        return BeaconFormResult(BeaconFormCode.OK, view, burn, plume, "测算完成")
    }

    /**
     * 几何视距随高度平方根增长；天气系数线性折减，晴朗(1)不折，最差(0)留 WEATHER_FLOOR。
     * 适用条件：高度非负、天气已在 0~1；max(height, 0.0) 仅作二次保险。
     */
    internal fun viewDistance(height: Double, weather: Double): Double {
        val geometric = VIEW_COEF * sqrt(max(height, 0.0))
        val factor = WEATHER_FLOOR + (1.0 - WEATHER_FLOOR) * weather
        return geometric * factor
    }

    /**
     * 燃烧时长 = 燃料 / 燃速。
     * 潮湿天（天气低）柴草难燃、耗时略长，故乘 0.8+0.2*weather 修正项；零燃料直接归零。
     */
    internal fun burnMinutes(fuel: Double, weather: Double): Double {
        if (fuel <= 0.0) return 0.0
        val damp = 0.8 + 0.2 * weather
        return fuel / BURN_RATE_KG_PER_MIN * damp
    }

    /**
     * 烟柱高度随燃料量平方根上升，风稳（天气高）烟柱更直更高；超出 PLUME_CAP_M 封顶。
     * 为什么用根式：柴堆越大烟柱越高，但边际递减，与根式增长形态吻合。
     */
    internal fun plumeHeight(fuel: Double, weather: Double): Double {
        if (fuel <= 0.0) return 0.0
        val raw = 6.0 * sqrt(fuel / 5.0) * (0.7 + 0.3 * weather)
        return min(raw, PLUME_CAP_M)
    }

    /**
     * 详细测算：在 evaluate 基础上补充分解因子与视距等级。
     * 失败时分解因子给零值、等级记近烽，保证 detail 永不返回空壳。
     */
    fun detail(input: BeaconFormInput): FormDetail {
        val result = evaluate(input)
        if (result.status != BeaconFormCode.OK) {
            val emptyBreakdown = FormBreakdown(0.0, 0.0, 0.0, 0.0)
            return FormDetail(result, emptyBreakdown, ViewGrade.NEAR.label)
        }
        val geometric = VIEW_COEF * sqrt(max(input.height, 0.0))
        val factor = WEATHER_FLOOR + (1.0 - WEATHER_FLOOR) * input.weather
        val damp = 0.8 + 0.2 * input.weather
        val drift = plumeDrift(input.fuel, input.weather)
        val grade = ViewGrade.of(result.viewDistanceKm)
        return FormDetail(result, FormBreakdown(geometric, factor, damp, drift), grade.label)
    }

    /**
     * 烟柱水平偏角估算：燃料越大烟柱越易被风推偏；天气低代表风大，偏角随之上浮。
     * 封顶 30 米偏角，防止根式在极巨燃料下失真。
     */
    internal fun plumeDrift(fuel: Double, weather: Double): Double {
        if (fuel <= 0.0) return 0.0
        val wind = 1.0 - weather
        return min(8.0 * sqrt(fuel / 5.0) * wind, 30.0)
    }

    /**
     * 可举烽次：按燃料量与单次标准耗柴 5 千克折算，向下取整。
     * 零燃料与负值统一归 0，不做四舍五入高估储备。
     */
    internal fun fuelSalvageTimes(fuel: Double): Int {
        if (fuel <= 0.0) return 0
        return (fuel / 5.0).toInt()
    }

    /** 视距等级落档，供 Stats 分档统计与测试核对口径复用。 */
    fun gradeOf(km: Double): ViewGrade = ViewGrade.of(km)

    /** 台高是否达到立烽最低规格（1 米）；低于规格记为不可靠墩台。 */
    fun isQualifiedHeight(height: Double): Boolean =
        height.isFinite() && height >= 1.0

    /**
     * 输入校验：返回问题清单而非抛异常，issues 为空即通过。
     * 为什么单独留校验入口：界面层可在测算前先提示哪一项越界，不必等错误码回传。
     */
    fun validate(input: BeaconFormInput): FormInputCheck {
        val issues = ArrayList<String>()
        if (!input.height.isFinite()) issues.add("高度为非有限值")
        else if (input.height < 0.0) issues.add("高度为负")
        if (!input.fuel.isFinite()) issues.add("燃料为非有限值")
        else if (input.fuel < 0.0) issues.add("燃料为负")
        if (!input.weather.isFinite()) issues.add("天气为非有限值")
        else if (input.weather < 0.0 || input.weather > 1.0) issues.add("天气越界")
        return FormInputCheck(issues.isEmpty(), issues)
    }

    /**
     * 烟柱估算体积：底面积按燃料堆半径折算，乘烟柱高度取三分之一锥积。
     * 用途：判断柴草堆能否撑出可见烟柱，零燃料或零高度直接归零。
     */
    internal fun plumeVolume(fuel: Double, plumeHeightM: Double): Double {
        if (fuel <= 0.0 || plumeHeightM <= 0.0) return 0.0
        val radius = sqrt(max(fuel, 0.0) / 3.14159)
        return 3.14159 * radius * radius * plumeHeightM / 3.0
    }

    /** 夜色加成：夜间火光穿透烟尘略强，视距乘 1.15；白天调用方不传此修正。 */
    internal fun nightBonus(viewKm: Double): Double = viewKm * 1.15
}
