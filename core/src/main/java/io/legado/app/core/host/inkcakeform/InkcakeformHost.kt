package io.legado.app.core.host.inkcakeform

// 研磨估算主机：纯函数集合，不持有状态、不读平台；同名入参两次调用结果逐字一致（幂等）。
object InkcakeformHost {

    // 零值占位：非法入参统一返回此 measure，字段全零，杜绝 null 与抛异常。
    private val ZERO_MEASURE = FormMeasure(0.0, 0.0, 0.0)

    // 先查有限性：NaN 与无穷大不参与任何比较与除法，优先于区间校验。
    private fun anyNonFinite(shape: CakeShape, record: GrindRecord): Boolean {
        val dims = listOf(shape.lengthMm, shape.widthMm, shape.thicknessMm)
        val rec = listOf(record.laps, record.waterMl)
        return (dims + rec).any { !it.isFinite() }
    }

    // 尺寸校验：三边都必须落在最小到最大尺寸区间内，任一边越界返尺寸错误码。
    private fun validateShape(shape: CakeShape): FormErrorCode {
        val inRange: (Double) -> Boolean = {
            it >= FormConstants.MIN_DIM_MM && it <= FormConstants.MAX_DIM_MM
        }
        if (!inRange(shape.lengthMm) || !inRange(shape.widthMm) || !inRange(shape.thicknessMm)) {
            return FormErrorCode.DIMENSION_INVALID
        }
        return FormErrorCode.OK
    }

    // 圈数校验：负圈数无物理意义；超上限视为录入错误。
    private fun validateLaps(laps: Double): FormErrorCode {
        if (laps < FormConstants.MIN_LAP || laps > FormConstants.MAX_LAP) {
            return FormErrorCode.LAP_INVALID
        }
        return FormErrorCode.OK
    }

    // 水量校验：负水无物理意义；超上限视为录入错误。
    private fun validateWater(water: Double): FormErrorCode {
        if (water < FormConstants.MIN_WATER_ML || water > FormConstants.MAX_WATER_ML) {
            return FormErrorCode.WATER_INVALID
        }
        return FormErrorCode.OK
    }

    // 墨锭体积（相对单位）：三边相乘，仅用于批次间相对比较，不换算克重。
    fun cakeVolume(shape: CakeShape): Double {
        return shape.lengthMm * shape.widthMm * shape.thicknessMm
    }

    // 释放墨量：体积乘圈数饱和函数。
    // 为什么用 laps 除以 laps 加半饱和圈数：墨锭可磨量有限，圈数再多也趋于饱和，线性外推会虚高。
    // 适用条件：正常研磨区间；干磨（零水）仍记墨量，浓度另按干墨口径收口。
    fun releasedInkVolume(shape: CakeShape, laps: Double): Double {
        val volume = cakeVolume(shape)
        val saturation = laps / (laps + FormConstants.HALF_SATURATION_LAP)
        return volume * saturation
    }

    // 浓度：墨量除以墨量加水折算；水量为零时墨量非负即记 1.0（干墨）；两者皆零记 0。
    // 为什么水量按 1 比 1 并入：水与墨粒量纲不同，按相对体积口径合并，仅服务注记排序。
    fun concentrationOf(inkVolume: Double, waterMl: Double): Double {
        if (inkVolume <= 0.0 && waterMl <= 0.0) return 0.0
        if (waterMl <= 0.0) return FormConstants.DRY_CONCENTRATION
        val total = inkVolume + waterMl
        if (total <= 0.0) return 0.0
        val ratio = inkVolume / total
        return ratio.coerceIn(0.0, 1.0)
    }

    // 干湿比：墨量相对水量的倍数；零水记 0，供统计判断墨色浓淡倾向。
    fun dryWetRatio(inkVolume: Double, waterMl: Double): Double {
        if (waterMl <= 0.0) return 0.0
        return (inkVolume / waterMl).coerceAtLeast(0.0)
    }

    // 蒸发损耗：基线加圈数累加；上限收口到 1.0，避免极端圈数给出大于 1 的占比。
    fun evaporationOf(laps: Double): Double {
        val byLap = laps / 100.0 * FormConstants.EVAPORATION_PER_HUNDRED_LAP
        return (FormConstants.BASE_EVAPORATION + byLap).coerceIn(0.0, 1.0)
    }

    // 每毫升可写字数：基数乘浓度乘存留比例；用于横向对比单墨液效率。
    fun charsPerMl(concentration: Double, evaporation: Double): Double {
        val kept = 1.0 - evaporation.coerceIn(0.0, 1.0)
        return FormConstants.BASE_WORDS_PER_ML * concentration * kept
    }

    // 可写字数：水量乘每毫升基数乘浓度乘存留比例。
    // 为什么先扣蒸发再乘浓度：蒸发先减少可用墨液总量，浓度再决定单位液量的落墨量。
    fun writableCharsOf(waterMl: Double, concentration: Double, evaporation: Double): Double {
        return waterMl * charsPerMl(concentration, evaporation)
    }

    // 校验入口：只判合法性，不出量；供 UI 前置拦截与测试断言。
    fun isValid(shape: CakeShape, record: GrindRecord): Boolean {
        if (anyNonFinite(shape, record)) return false
        return validateShape(shape) == FormErrorCode.OK &&
            validateLaps(record.laps) == FormErrorCode.OK &&
            validateWater(record.waterMl) == FormErrorCode.OK
    }

    // 主入口：按 有限性 到 尺寸 到 圈数 到 水量 的优先级返回首个错误码；全部通过才估算。
    fun measure(shape: CakeShape, record: GrindRecord): FormOutcome {
        if (anyNonFinite(shape, record)) {
            return FormOutcome(false, FormErrorCode.NON_FINITE.code, FormErrorCode.NON_FINITE.reason, ZERO_MEASURE)
        }
        val shapeError = validateShape(shape)
        if (shapeError != FormErrorCode.OK) {
            return FormOutcome(false, shapeError.code, shapeError.reason, ZERO_MEASURE)
        }
        val lapError = validateLaps(record.laps)
        if (lapError != FormErrorCode.OK) {
            return FormOutcome(false, lapError.code, lapError.reason, ZERO_MEASURE)
        }
        val waterError = validateWater(record.waterMl)
        if (waterError != FormErrorCode.OK) {
            return FormOutcome(false, waterError.code, waterError.reason, ZERO_MEASURE)
        }
        val inkVolume = releasedInkVolume(shape, record.laps)
        val evaporation = evaporationOf(record.laps)
        val concentration = concentrationOf(inkVolume, record.waterMl)
        val chars = writableCharsOf(record.waterMl, concentration, evaporation)
        val measure = FormMeasure(concentration, chars, evaporation)
        return FormOutcome(true, FormErrorCode.OK.code, FormErrorCode.OK.reason, measure)
    }

    // 便捷重载：直接传标量，便于脚本与测试构造记录。
    fun measure(
        lengthMm: Double,
        widthMm: Double,
        thicknessMm: Double,
        laps: Double,
        waterMl: Double
    ): FormOutcome {
        return measure(CakeShape(lengthMm, widthMm, thicknessMm), GrindRecord(laps, waterMl))
    }

    // 文字注记：把量转成短句，供清单展示；非法条目统一记“未入墨”。
    fun describe(outcome: FormOutcome): String {
        if (!outcome.ok) return "未入墨：" + outcome.reason
        val m = outcome.measure
        return "浓度 ${m.concentration.coerceIn(0.0, 1.0)}，约 ${m.writableChars} 字，蒸发 ${m.evaporationRatio}"
    }
}
