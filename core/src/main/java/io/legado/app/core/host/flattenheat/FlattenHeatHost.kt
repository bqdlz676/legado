package io.legado.app.core.host.flattenheat

/**
 * 书页熨平温度判定（纯 JVM 整数；不涉及时钟与平台类）。
 * 温度区间 0–1000；焦黄阈值固定 800；安全上限随纸性由嫩到厚上调。
 */
class FlattenHeatHost {

    private val floorTemperature = 100
    private val scorchThreshold = 800
    private val maxTemperature = 1000

    /** 各纸性安全上限：宣纸最嫩，铜版纸最耐热。 */
    fun safeUpperOf(paper: FlattenHeatPaper): Int = when (paper) {
        FlattenHeatPaper.Xuan -> 500
        FlattenHeatPaper.Plain -> 700
        FlattenHeatPaper.Thick -> 800
        FlattenHeatPaper.Coated -> 900
    }

    /** 焦黄判定：温度严格大于 800，等于 800 不焦。 */
    fun isScorched(temperature: Int): Boolean = temperature > scorchThreshold

    /**
     * 建议温度：低于起步温补到起步温；高于安全上限压到安全上限；区间内保留实测温。
     */
    fun suggestOf(temperature: Int, paper: FlattenHeatPaper): Int {
        val upper = safeUpperOf(paper)
        return when {
            temperature < floorTemperature -> floorTemperature
            temperature > upper -> upper
            else -> temperature
        }
    }

    /**
     * 主判定：温度小于 0 或大于 1000 → Failed；温度等于 0 → Empty；
     * 超安全上限 → Degraded；其余 → Ready。
     * 先判整体越界再按纸性分安全上限，避免越界负值或超量程温度混进分档与焦黄判定。
     */
    fun judge(temperature: Int, paper: FlattenHeatPaper): FlattenHeatModel {
        if (temperature < 0 || temperature > maxTemperature) {
            return FlattenHeatModel(
                temperature = temperature,
                paper = paper,
                safeUpper = safeUpperOf(paper),
                scorched = false,
                suggested = 0,
                state = FlattenHeatState.Failed,
            )
        }
        val upper = safeUpperOf(paper)
        val state = when {
            temperature == 0 -> FlattenHeatState.Empty
            temperature > upper -> FlattenHeatState.Degraded
            else -> FlattenHeatState.Ready
        }
        return FlattenHeatModel(
            temperature = temperature,
            paper = paper,
            safeUpper = upper,
            scorched = isScorched(temperature),
            suggested = suggestOf(temperature, paper),
            state = state,
        )
    }
}
