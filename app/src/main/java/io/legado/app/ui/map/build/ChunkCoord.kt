package io.legado.app.ui.map.build

/**
 * 区块坐标：二维地块定位，x 为东西轴，z 为南北轴（沿用世界坐标惯用 z 轴，避免与高度 y 混淆）。
 * 不可变；summaryKey 是跨存档稳定的字符串键，断点恢复与隔离判定都按它对齐。
 */
data class ChunkCoord(val x: Int, val z: Int) {

    /** 存档与摘要使用的稳定键：格式 x:z，不依赖对象遍历序。 */
    val summaryKey: String get() = "$x:$z"

    override fun toString(): String = summaryKey
}
