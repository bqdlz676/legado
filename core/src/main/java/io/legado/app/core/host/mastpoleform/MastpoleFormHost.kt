package io.legado.app.core.host.mastpoleform

import kotlin.math.sin

/**
 * 桅帆推算主机：输入桅高、帆面积、受风角，输出推进力、倾覆力矩、稳度余量。
 * 设计取舍：本模块不接风速与船型，风压与帆心高度都用经验常量折算，
 * 目的是给出可重复、可注记的相对量，而非工程级造船数据。
 */
class MastpoleFormHost {

    // 参考风压（折算单位）：固定风场假设，使注记只随帆面与角度变化，便于横比。
    private val referencePressure = 40.0

    // 帆翼升力系数：薄帆在中小受风角下的经验取值，90 度正横时取满系数。
    private val liftCoefficient = 0.85

    // 帆心相对桅高的悬挂比例：帆的受风合力作用点约在桅高 55% 处，力矩臂按此折算。
    private val sailCenterRatio = 0.55

    // 单位回正力矩基线系数：无船宽与排水量输入时，用桅高代理稳度基线，
    // 桅越高基线越大；这是注记口径，真实回正力矩应由船型参数另行计算。
    private val rightingBaselineFactor = 120.0

    /**
     * 主入口：三段式校验后推算。越界返回带错误码的模型，绝不抛异常；
     * 派生量在出错时归零，保证下游拿到的是确定对象而非 NaN 链。
     */
    fun evaluate(
        mastHeight: Double,
        sailArea: Double,
        windAngleDeg: Double
    ): MastpoleFormModel {
        val heightError = validateHeight(mastHeight)
        if (heightError != null) {
            return fail(MastpoleFormModel.CODE_MAST_HEIGHT, heightError, mastHeight, sailArea, windAngleDeg)
        }
        val areaError = validateArea(sailArea)
        if (areaError != null) {
            return fail(MastpoleFormModel.CODE_SAIL_AREA, areaError, mastHeight, sailArea, windAngleDeg)
        }
        val angleError = validateAngle(windAngleDeg)
        if (angleError != null) {
            return fail(MastpoleFormModel.CODE_WIND_ANGLE, angleError, mastHeight, sailArea, windAngleDeg)
        }

        val projected = projectedAreaOf(sailArea, windAngleDeg)
        // 推进力 = 参考风压 × 投影面积 × 升力系数；投影为零时推进力即为零。
        val thrust = referencePressure * projected * liftCoefficient
        // 倾覆力矩 = 推进力 × 力矩臂；力矩臂随桅高放大，桅越高越易倾侧。
        val leverArm = mastHeight * sailCenterRatio
        val heelMoment = thrust * leverArm
        // 回正力矩基线由桅高代理；基线为零时（理论下限附近）把余量锁零，避免除零。
        val rightingMoment = rightingMomentOf(mastHeight)
        val stabilityMargin = if (rightingMoment <= 0.0) {
            0.0
        } else {
            val raw = (rightingMoment - heelMoment) / rightingMoment
            // 余量归一化到 [-1, 1]：小于 -1 表示严重倾侧，大于 1 无意义，两端锁边。
            raw.coerceIn(-1.0, 1.0)
        }
        // 效率相对参照推力折算到 0..1：只用于同批横比，不代表绝对帆效。
        val efficiency = (thrust / MastpoleFormModel.EFFICIENCY_REF_THRUST).coerceIn(0.0, 1.0)

        return MastpoleFormModel(
            mastHeight = mastHeight,
            sailArea = sailArea,
            windAngleDeg = windAngleDeg,
            projectedArea = projected,
            thrust = thrust,
            heelMoment = heelMoment,
            rightingMoment = rightingMoment,
            stabilityMargin = stabilityMargin,
            efficiency = efficiency,
            errorCode = MastpoleFormModel.CODE_OK,
            errorMessage = ""
        )
    }

    /** 投影帆面：帆面与来风夹角的正弦决定有效受风面积；0 与 180 度投影为零。 */
    fun projectedAreaOf(sailArea: Double, windAngleDeg: Double): Double {
        return sailArea * sin(degToRad(windAngleDeg))
    }

    /** 角度转弧度：kotlin.math 未提供该顶层函数，按 π/180 折算。 */
    private fun degToRad(deg: Double): Double = deg * Math.PI / 180.0

    /** 回正力矩基线：桅高代理稳度的经验折算，单独暴露便于注记与对照。 */
    fun rightingMomentOf(mastHeight: Double): Double {
        return rightingBaselineFactor * mastHeight
    }

    /** 桅高校验：先判非数值，再判区间；NaN 与 ±∞ 一并归入越界。 */
    private fun validateHeight(value: Double): String? {
        if (value.isNaN()) return "桅高为非数值"
        if (value < MastpoleFormModel.MAST_HEIGHT_MIN) return "桅高低于下限"
        if (value > MastpoleFormModel.MAST_HEIGHT_MAX) return "桅高超上限"
        return null
    }

    /** 帆面积校验：面积不可为负；0 是合法收帆态，不报越界。 */
    private fun validateArea(value: Double): String? {
        if (value.isNaN()) return "帆面积为非数值"
        if (value < MastpoleFormModel.SAIL_AREA_MIN) return "帆面积为负"
        if (value > MastpoleFormModel.SAIL_AREA_MAX) return "帆面积超上限"
        return null
    }

    /** 受风角校验：负值表示方向非法；超过 180 度属于角度折叠，应由调用方先归约。 */
    private fun validateAngle(value: Double): String? {
        if (value.isNaN()) return "受风角为非数值"
        if (value < MastpoleFormModel.ANGLE_MIN) return "受风角为负"
        if (value > MastpoleFormModel.ANGLE_MAX) return "受风角超 180 度"
        return null
    }

    /** 错误对象构造：保留原始入参便于注记回溯，派生量全部归零。 */
    private fun fail(
        code: Int,
        message: String,
        mastHeight: Double,
        sailArea: Double,
        windAngleDeg: Double
    ): MastpoleFormModel {
        return MastpoleFormModel(
            mastHeight = mastHeight,
            sailArea = sailArea,
            windAngleDeg = windAngleDeg,
            projectedArea = 0.0,
            thrust = 0.0,
            heelMoment = 0.0,
            rightingMoment = 0.0,
            stabilityMargin = 0.0,
            efficiency = 0.0,
            errorCode = code,
            errorMessage = message
        )
    }

    /**
     * 注记建议：把一条模型里值得提醒的情形逐条列出，供展示层落文案。
     * 规则只依赖已算好的派生量，不重新校验入参；非法模型返回错误说明一条。
     */
    fun advise(model: MastpoleFormModel): List<String> {
        if (!model.isValid) return listOf(model.errorMessage)
        val notes = mutableListOf<String>()
        if (model.projectedArea <= 0.0) notes.add("受风角贴近顺风向，投影帆面为零，几乎不产生推力")
        if (model.isMarginLow) notes.add("稳度余量低于警戒线，建议收帆或减小受风角")
        if (model.sailArea > MastpoleFormModel.SAIL_AREA_MAX * 0.8) notes.add("帆面偏大，倾覆力矩随桅高放大")
        if (model.windAngleDeg > 120.0) notes.add("大角度吃风，投影效率回落，注意舷侧受力")
        if (notes.isEmpty()) notes.add("注记正常：推进力与稳度余量均在可接受范围")
        return notes
    }

    /** 两条模型按稳度余量比较：余量高者在前；非法条目排到最后。 */
    fun compareByMargin(a: MastpoleFormModel, b: MastpoleFormModel): Int {
        if (!a.isValid && !b.isValid) return 0
        if (!a.isValid) return 1
        if (!b.isValid) return -1
        return b.stabilityMargin.compareTo(a.stabilityMargin)
    }

    /** 批量注记：逐条调用主入口，结果顺序与输入一致；单条非法不影响其余条目。 */
    fun evaluateAll(inputs: List<Triple<Double, Double, Double>>): List<MastpoleFormModel> {
        return inputs.map { (h, a, angle) -> evaluate(h, a, angle) }
    }

    /** 批量推进力合计：只计有效条目；空批或全非法返回零。 */
    fun totalThrust(models: List<MastpoleFormModel>): Double {
        return models.filter { it.isValid }.sumOf { it.thrust }
    }

    /** 批量平均稳度余量：只计有效条目；空批返回零，避免除零。 */
    fun averageMargin(models: List<MastpoleFormModel>): Double {
        val valid = models.filter { it.isValid }
        if (valid.isEmpty()) return 0.0
        return valid.sumOf { it.stabilityMargin } / valid.size
    }

    /** 批量最大倾覆力矩：空批或全非法返回零。 */
    fun maxHeel(models: List<MastpoleFormModel>): Double {
        return models.filter { it.isValid }.maxOfOrNull { it.heelMoment } ?: 0.0
    }

    /** 帆面是否偏大：超过上限八成即视为大帆，注记层据此提示控帆。 */
    fun isSailOversized(model: MastpoleFormModel): Boolean {
        return model.isValid && model.sailArea > MastpoleFormModel.SAIL_AREA_MAX * 0.8
    }

    /** 力矩臂折算：倾覆力矩 / 推进力即合力作用高度；推力为零时回零，避免除零。 */
    fun leverArmOf(model: MastpoleFormModel): Double {
        if (!model.isValid || model.thrust <= 0.0) return 0.0
        return model.heelMoment / model.thrust
    }
}
