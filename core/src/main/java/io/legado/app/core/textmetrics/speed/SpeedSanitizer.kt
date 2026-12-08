package io.legado.app.core.textmetrics.speed

/**
 * 速度模型清洗：把两条速度夹紧到 [60,1500] 区间。
 * 异常低值（近乎无法翻页）与异常高值（测量失真）都需归一到合法带内。
 */
object SpeedSanitizer {

    // 速度合法区间下限：每分钟至少 60 字符/词，低于此视为未校准脏数据。
    private const val MIN_SPEED = 60

    // 速度合法区间上限：每分钟 1500，高于此视为采样失真，不可直接用于 ETA。
    private const val MAX_SPEED = 1500

    /** 返回夹紧后的新模型；不修改入参，保持模型不可变语义。 */
    fun clamp(model: ReadSpeedModel): ReadSpeedModel {
        return ReadSpeedModel(
            cjkPerMinute = model.cjkPerMinute.coerceIn(MIN_SPEED, MAX_SPEED),
            latinPerMinute = model.latinPerMinute.coerceIn(MIN_SPEED, MAX_SPEED)
        )
    }
}
