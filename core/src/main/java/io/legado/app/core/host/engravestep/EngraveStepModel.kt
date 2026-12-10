package io.legado.app.core.host.engravestep

/**
 * 残泐阶（engravestep）口径：按可识字率把碑刻切为五阶——完、微泐、半泐、重泐、漫漶。
 *
 * 适用条件：可识字率 = 可辨识字数 / 碑面总字数，取值域 [0,1]；
 * 阶边界与等值归属在本模型写死，不在 Host 层临时调整，保证前后批次口径一致。
 */

/** 五阶枚举：lower 为含入下界，upper 为不含上界；边界等值归属下界所在阶。 */
enum class EngraveStep(
    val level: Int,
    val label: String,
    val lowerBound: Double,
    val upperBound: Double,
    val description: String
) {
    INTACT(0, "完", 0.95, 1.01, "字面基本完好，绝大多数字可辨识"),
    SLIGHT(1, "微泐", 0.80, 0.95, "仅边角少数字残损，通读不受影响"),
    HALF(2, "半泐", 0.60, 0.80, "近半文字漫漶，需结合上下文推断"),
    SEVERE(3, "重泐", 0.30, 0.60, "残损严重，可识字仅余三到六成"),
    FADED(4, "漫漶", 0.00, 0.30, "字面漫漶殆尽，仅余零星残笔"),
    UNKNOWN(-1, "未定", 0.0, 0.0, "入参非法或非数值，未参与落阶");

    /** 本阶是否为有效落阶：UNKNOWN 不计入分布统计。 */
    val isKnown: Boolean get() = this != UNKNOWN

    /** 是否仍属可读：完与微泐通读无碍，半泐及以下归为残损待考。 */
    val isReadable: Boolean get() = this == INTACT || this == SLIGHT

    /** 阶代表率：取区间中点，供缺率样本补一个不偏不倚的参考值。 */
    val midRate: Double
        get() = if (isKnown) (lowerBound + upperBound) / 2.0 else NEUTRAL_RATE

    companion object {
        /** 阶边界表：顺序即阶序，供上层展示边界与做口径核对。 */
        val BOUNDARIES: List<EngraveStep> = listOf(INTACT, SLIGHT, HALF, SEVERE, FADED)

        /** 非数值率的中性参考值：不取整阶中点，避免把未定样本硬归入某一阶。 */
        const val NEUTRAL_RATE: Double = 0.5
    }
}

/** 单条待落阶样本：rate 为可识字率，tag 为可选的碑名或编号，仅作追溯标注。 */
data class EngraveStepSample(
    val rate: Double,
    val tag: String = ""
)

/**
 * 落阶结论：非法入参也返回确定对象，step 为 UNKNOWN，不产生 null。
 *
 * @param tieNote 等值归属说明：命中边界时写死归属哪一阶，避免复核时口径分歧。
 * @param readable 是否仍属可读，随阶位带出，省得上层再判一次。
 */
data class EngraveStepResult(
    val step: EngraveStep,
    val rate: Double,
    val tag: String,
    val bandLabel: String,
    val readable: Boolean,
    val tieNote: String
) {
    companion object {
        /** 合法率下界：录入率不可能为负。 */
        const val RATE_MIN: Double = 0.0

        /** 合法率上界：可识字不超过总字数。 */
        const val RATE_MAX: Double = 1.0
    }
}
