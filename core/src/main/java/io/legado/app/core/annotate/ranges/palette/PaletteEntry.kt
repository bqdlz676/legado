package io.legado.app.core.annotate.ranges.palette

/**
 * 选定色阶条目（不可变纯数据）：语义 token 名 + 原类型键 + 深浅套配 + 是否兜底命中。
 *
 * @param tokenName 基础语义色 token 名（非颜色值；上层按主题解析为实际色）
 * @param kind 入参类型键；兜底命中时为原未知键，便于上层回显「未知类型走了兜底」
 * @param shades 亮色 / 暗色 token 名套配
 * @param matchedFallback true = 该类型未知，落在兜底条目上
 */
data class PaletteEntry(
    val tokenName: String,
    val kind: String,
    val shades: ShadePair,
    val matchedFallback: Boolean,
)
