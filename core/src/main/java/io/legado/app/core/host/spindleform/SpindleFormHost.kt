package io.legado.app.core.host.spindleform

import kotlin.math.PI
import kotlin.math.isFinite
import kotlin.math.pow

/**
 * 锭杆形制计算入口（Host 层）。
 *
 * 职责：把锭长、锭径、转速三个原始量校验后折算成产量、捻度、动力。
 * 设计约束：全程不抛异常；非法入参返回带错误码的兜底模型；所有除法先判分母，
 * 杜绝除零与无穷值进入结果集。
 */
class SpindleFormHost {

    /**
     * 评估单锭形制。
     *
     * @param spindleLengthM 锭长（米）
     * @param spindleDiameterMm 锭径（毫米）
     * @param rotationRpm 转速（转/分）
     * @return 确定模型对象；错误码非 OK 时三项指标均为 0.0
     */
    fun evaluate(spindleLengthM: Double, spindleDiameterMm: Double, rotationRpm: Double): SpindleFormModel {
        // 第一关：非数值先拦。NaN 与无穷大参与比较会静默失真，必须在边界判定之前剔除。
        if (!spindleLengthM.isFinite() || !spindleDiameterMm.isFinite() || !rotationRpm.isFinite()) {
            return SpindleFormModel.fallback(spindleLengthM, spindleDiameterMm, rotationRpm, SpindleFormModel.CODE_NAN)
        }

        // 第二关：锭长边界。越界即返回，不再继续折算，避免错误量纲污染下游。
        if (spindleLengthM < SpindleFormConst.LENGTH_MIN_M || spindleLengthM > SpindleFormConst.LENGTH_MAX_M) {
            return SpindleFormModel.fallback(spindleLengthM, spindleDiameterMm, rotationRpm, SpindleFormModel.CODE_LEN)
        }

        // 第三关：锭径边界。零径在此被拦截，后面的周长与捻度除法不会碰到分母 0。
        if (spindleDiameterMm <= 0.0 || spindleDiameterMm < SpindleFormConst.DIAMETER_MIN_MM ||
            spindleDiameterMm > SpindleFormConst.DIAMETER_MAX_MM
        ) {
            return SpindleFormModel.fallback(spindleLengthM, spindleDiameterMm, rotationRpm, SpindleFormModel.CODE_DIAM)
        }

        // 第四关：转速边界。负转速在纺纱口径下无物理意义，一并归入越界。
        if (rotationRpm < SpindleFormConst.SPEED_MIN_RPM || rotationRpm > SpindleFormConst.SPEED_MAX_RPM) {
            return SpindleFormModel.fallback(spindleLengthM, spindleDiameterMm, rotationRpm, SpindleFormModel.CODE_SPEED)
        }

        // 锭径由毫米换算成米，后续周长、截面积都以米制为准，量纲统一才可比。
        val diameterM = spindleDiameterMm / 1000.0

        // 每转卷绕纱长等于锭杆周长；周长只由锭径决定，与锭长无关。
        val circumferenceM = PI * diameterM

        // 小时卷绕纱长（米/时）：每转周长 × 每分钟转数 × 60 分钟。
        // 适用条件：假定纱线沿锭杆表面单层密绕，多层叠绕的容纱量差异不纳入本注记。
        val lengthPerHourM = circumferenceM * rotationRpm * 60.0

        // 单锭小时产量（公斤/时）：tex 为克/千米，米/时 × tex 再折克、折公斤，
        // 故除以 1e6。基准线密度缺省取中支纱，仅做锭间相对比较。
        val outputPerHourKg = lengthPerHourM * SpindleFormConst.BASE_TEX / 1_000_000.0

        // 几何捻度（捻/米）：锭转速除以前罗拉等效输出线速度（米/分）。
        // 输出线速度按周长 × 转速推定，化简后捻度与锭径周长成反比；
        // 转速影响产量但不改变本模型下的几何捻度，这一限制在注释中写明，避免误用。
        val outputSpeedMPerMin = circumferenceM * rotationRpm
        val twistPerMeter = if (outputSpeedMPerMin > 0.0) rotationRpm / outputSpeedMPerMin else 0.0

        // 需动力（瓦）：轴承空载阻力随转速线性增长；摩擦风阻随转速、直径平方、
        // 锭长增长（回转件越大越长，搅动空气与接触摩擦的截面越大）。
        val bearingDrag = SpindleFormConst.K_BEARING * rotationRpm
        val windDrag = SpindleFormConst.K_DRAG * rotationRpm * diameterM.pow(2) * spindleLengthM
        val powerNeededWatt = bearingDrag + windDrag

        return SpindleFormModel(
            spindleLengthM = spindleLengthM,
            spindleDiameterMm = spindleDiameterMm,
            rotationRpm = rotationRpm,
            outputPerHourKg = outputPerHourKg,
            twistPerMeter = twistPerMeter,
            powerNeededWatt = powerNeededWatt,
            errorCode = SpindleFormModel.CODE_OK
        )
    }

    /**
     * 批量评估：逐条独立折算，单条失败不影响其余条目。
     * 返回顺序与入参顺序一致，便于上层按原批号对账。
     */
    fun evaluateAll(
        lengths: List<Double>,
        diametersMm: List<Double>,
        rpms: List<Double>
    ): List<SpindleFormModel> {
        // 三列长度不齐时按最短列截断：缺数据的位置不臆造，短列优先保护口径。
        val rowCount = minOf(lengths.size, diametersMm.size, rpms.size)
        val result = ArrayList<SpindleFormModel>(rowCount)
        for (i in 0 until rowCount) {
            result.add(evaluate(lengths[i], diametersMm[i], rpms[i]))
        }
        return result
    }

    /**
     * 锭杆周长折算助手。
     * 单独抽出是因为周长在产量、捻度两处复用；入口先判锭径为正且有限，
     * 外部复用时不会再次踩到除零与非数值问题。
     *
     * @param diameterMm 锭径（毫米）
     * @return 周长（米）；非法锭径返回 0.0
     */
    fun circumference(diameterMm: Double): Double {
        if (diameterMm <= 0.0 || !diameterMm.isFinite()) return 0.0
        return PI * diameterMm / 1000.0
    }

    /**
     * 产量定性档位：低产 / 中产 / 高产 / 无效。
     * 阈值取自常量区，档位只用于界面标色与粗筛，不参与定量排序。
     */
    fun outputGrade(model: SpindleFormModel): String = when {
        !model.isValid -> "无效"
        model.outputPerHourKg < SpindleFormConst.LOW_OUTPUT_KG -> "低产"
        model.outputPerHourKg < SpindleFormConst.HIGH_OUTPUT_KG -> "中产"
        else -> "高产"
    }

    /**
     * 两锭产量对比，供外部排序直接接入。
     * 返回值沿用 compareTo 约定：负为前、正为后、零为持平；非法锭兜底值为 0。
     */
    fun compareByOutput(a: SpindleFormModel, b: SpindleFormModel): Int =
        a.outputPerHourKg.compareTo(b.outputPerHourKg)

    /**
     * 动力定性档位：按估算瓦数分轻 / 中 / 重三档。
     * 档位边界与产量档解耦：动力偏大不一定产量高，需结合产量档一起看。
     */
    fun powerGrade(model: SpindleFormModel): String = when {
        !model.isValid -> "无效"
        model.powerNeededWatt < LIGHT_POWER_W -> "轻载"
        model.powerNeededWatt < HEAVY_POWER_W -> "中载"
        else -> "重载"
    }

    private companion object {
        /** 轻载动力阈值（瓦）：低于此值为轻载。 */
        const val LIGHT_POWER_W = 0.5

        /** 重载动力阈值（瓦）：达到此值为重载，介于两者之间为中载。 */
        const val HEAVY_POWER_W = 2.0
    }
}
