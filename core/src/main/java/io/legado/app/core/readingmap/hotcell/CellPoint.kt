package io.legado.app.core.readingmap.hotcell

/**
 * 一次阅读位置采样（不可变纯数据，落格层输入件）。
 *
 * 〔口径〕x / y 为页内归一化坐标 [0,1]：0 = 左 / 上缘，1 = 右 / 下缘；
 * [weight] 为该笔停留权重（毫秒或权重分），重复落格时累加；
 * [atMs] 为采样时刻毫秒戳，由调用方入参，本件不读系统钟，保证纯函数可复算。
 *
 * 〔为什么坐标用归一化〕上层页面尺寸随机型变化，落格层不接触真实像素，
 * 同一批采样在不同尺寸页面上落格口径一致。
 *
 * @property x 横向归一化坐标；NaN / ±Inf 在落格时剔入留痕
 * @property y 纵向归一化坐标
 * @property weight 停留权重；负数落格时剔入留痕，不暗中归零（避免脏权重污染色阶）
 * @property atMs 采样时刻毫秒戳（nowMs 入参）；< 0 视为非法
 */
data class CellPoint(
    val x: Double,
    val y: Double,
    val weight: Long,
    val atMs: Long,
)
