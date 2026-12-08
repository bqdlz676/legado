package io.legado.app.core.host.saltpanform

import kotlin.math.isFinite
import kotlin.math.max

/**
 * 形制计算宿主：校验先行，非法入参返回错误码对象；
 * 全程不抛异常、不除零。适用条件与模型层一致，单池单算，不做跨池分摊。
 */
class SaltpanFormHost {

    /**
     * 校验入口：先查数值有效性，再查各量区间；
     * 顺序不能反：NaN 参与区间比较会失真，必须先用 isFinite 挡在最前面。
     */
    fun validate(input: SaltpanFormInput): Int {
        if (!input.area.isFinite() || !input.depth.isFinite() || !input.evapMmPerDay.isFinite()) {
            return ERR_NUMERIC
        }
        if (input.area == 0.0) {
            // 零面积是除零高危点：单位出盐量要按面积折算，单列错误码便于兜底模块识别。
            return ERR_ZERO_AREA
        }
        if (input.area < 0.0 || input.area < AREA_MIN_M2 || input.area > AREA_MAX_M2) {
            return ERR_AREA
        }
        if (input.depth < DEPTH_MIN_M || input.depth > DEPTH_MAX_M) {
            return ERR_DEPTH
        }
        if (input.evapMmPerDay < EVAP_MIN_MM || input.evapMmPerDay > EVAP_MAX_MM) {
            return ERR_EVAP
        }
        return ERR_OK
    }

    /**
     * 计算入口：错误码非 0 时返回全零结果；合法时套三条公式。
     * 返回值永远是非空对象，调用方读 errorCode 即可分流。
     */
    fun compute(input: SaltpanFormInput): SaltpanFormResult {
        val code = validate(input)
        if (code != ERR_OK) {
            return SaltpanFormResult(
                area = input.area,
                depth = input.depth,
                evapMmPerDay = input.evapMmPerDay,
                yieldPerAreaKgPerDay = 0.0,
                brineVolumeM3 = 0.0,
                brineMassT = 0.0,
                cycleDays = 0.0,
                errorCode = code,
                message = messageOf(code)
            )
        }
        // 卤水存量体积：面积乘水深，量纲 m × ㎡ = m³；水深为瞬时水深，未扣蒸发损耗。
        val volume = input.area * input.depth
        // 卤水存量质量：体积乘卤水密度；密度取模型常量，近似口径，不做温度修正。
        val massT = volume * BRINE_DENSITY_T_PER_M3
        // 日蒸发水层 m：mm 折 m 除以 1000，供周期与出盐共用，避免两处各算一遍漂移。
        val evapM = input.evapMmPerDay / 1000.0
        // 单位出盐量：每平米每日蒸发水层 × 卤水密度 × 含盐率，再折成 kg；
        // 为什么这样算：蒸发失水后盐留在晶面，析出量与失水量成正比；
        // 适用条件：近饱和卤水，老卤含盐率更高，需替换 BRINE_SALT_RATIO 后再用。
        val yieldPerArea = evapM * BRINE_DENSITY_T_PER_M3 * BRINE_SALT_RATIO * 1000.0
        // 结晶周期：可蒸发水深 = 当前水深 − 起盐残留水深；
        // 蒸发量为零时卤水不下降，周期不可估，用 −1 哨兵表示停滞，绝不拿零去除；
        // 水深已低于残留深度时周期记 0，即已到起盐点。
        val cycle = if (evapM <= 0.0) {
            -1.0
        } else {
            max(0.0, input.depth - HARVEST_RESIDUAL_DEPTH_M) / evapM
        }
        return SaltpanFormResult(
            area = input.area,
            depth = input.depth,
            evapMmPerDay = input.evapMmPerDay,
            yieldPerAreaKgPerDay = yieldPerArea,
            brineVolumeM3 = volume,
            brineMassT = massT,
            cycleDays = cycle,
            errorCode = ERR_OK,
            message = "计算完成"
        )
    }

    /** 错误码转人话：文案只做日志与界面注记，判读以 code 为准，文案改动不影响逻辑。 */
    private fun messageOf(code: Int): String = when (code) {
        ERR_OK -> "计算完成"
        ERR_AREA -> "面积越界"
        ERR_DEPTH -> "水深越界"
        ERR_EVAP -> "蒸发量越界"
        ERR_NUMERIC -> "参数含 NaN 或无穷"
        ERR_ZERO_AREA -> "面积为零，防除零拦截"
        else -> "未知错误"
    }

    /**
     * 单池日总出盐量 kg：单位出盐量乘面积；
     * 为什么单独抽方法：Stats 汇总总出盐时复用同一口径，避免各写一遍乘法。
     */
    fun dailyYieldKg(result: SaltpanFormResult): Double {
        if (result.errorCode != ERR_OK) return 0.0
        return result.yieldPerAreaKgPerDay * result.area
    }

    /** 存量折盐量 t：卤水体积乘密度再乘含盐率；非法池记 0，不把卤水质量误当盐量。 */
    fun saltReserveT(result: SaltpanFormResult): Double {
        if (result.errorCode != ERR_OK) return 0.0
        return result.brineVolumeM3 * BRINE_DENSITY_T_PER_M3 * BRINE_SALT_RATIO
    }

    /** 日失水体积 m³：面积乘日蒸发水层；蒸发停滞时记 0。 */
    fun dailyWaterLossM3(result: SaltpanFormResult): Double {
        if (result.errorCode != ERR_OK) return 0.0
        val evapM = result.evapMmPerDay / 1000.0
        return result.area * evapM
    }

    /**
     * N 日后剩余水深 m：当前水深减去 N 日蒸发水层，夹到零；
     * 蒸发停滞（周期哨兵 −1）时水深不变；天数非正按零日处理。
     */
    fun depthAfterDays(result: SaltpanFormResult, days: Int): Double {
        if (result.errorCode != ERR_OK || days <= 0) return result.depth
        val evapM = result.evapMmPerDay / 1000.0
        if (evapM <= 0.0) return result.depth
        val remain = result.depth - evapM * days
        return max(0.0, remain)
    }

    /** N 日累计出盐 kg：日盐量乘天数；非法池与非正天数记 0。 */
    fun projectedYieldKg(result: SaltpanFormResult, days: Int): Double {
        if (result.errorCode != ERR_OK || days <= 0) return 0.0
        return dailyYieldKg(result) * days
    }

    /**
     * 出盐档位：按单位出盐量落 LOW/MID/HIGH；
     * 非法池一律归 LOW 占位，档位只做排产注记，不参与计分。
     */
    fun yieldBand(result: SaltpanFormResult): YieldBand {
        if (result.errorCode != ERR_OK) return YieldBand.LOW
        return when {
            result.yieldPerAreaKgPerDay < YIELD_BAND_LOW -> YieldBand.LOW
            result.yieldPerAreaKgPerDay < YIELD_BAND_MID -> YieldBand.MID
            else -> YieldBand.HIGH
        }
    }

    /** 水深档位：按当前水深落浅/中/深；非法池归浅池占位。 */
    fun depthBand(result: SaltpanFormResult): DepthBand {
        if (result.errorCode != ERR_OK) return DepthBand.SHALLOW
        return when {
            result.depth < DepthBand.SHALLOW.high -> DepthBand.SHALLOW
            result.depth < DepthBand.MID.high -> DepthBand.MID
            else -> DepthBand.DEEP
        }
    }

    /**
     * 是否临近起盐：水深已到残留深度附近（0.05 m 内）视为可安排收池；
     * 蒸发停滞的池不做临近判断，避免把不下降的空池误判为将起盐。
     */
    fun nearHarvest(result: SaltpanFormResult): Boolean {
        if (result.errorCode != ERR_OK || result.cycleDays < 0.0) return false
        return result.depth <= HARVEST_RESIDUAL_DEPTH_M + 0.03
    }

    /** 单池一句话注记：错误码在前，合法池给档位与周期；供日志与列表副标题使用。 */
    fun describe(result: SaltpanFormResult): String {
        if (result.errorCode != ERR_OK) return messageOf(result.errorCode)
        return "${yieldBand(result).label} · 周期 ${String.format("%.1f", result.cycleDays)} 日"
    }
}
