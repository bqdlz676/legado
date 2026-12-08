package io.legado.app.core.nightdim.auto

/**
 * 一条环境光采样；lux 为纯数值照度，atMs 由调用方传入毫秒时间戳，不读系统时钟。
 */
data class AmbientSample(
    val lux: Float,  // 环境照度，映射到亮度时再归一化；负值按 0 处理。
    val atMs: Long   // 采样时刻毫秒；测试固定时间戳即可做确定性断言。
)
