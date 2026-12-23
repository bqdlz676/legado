package io.legado.app.core.readingmap.hotblur

/**
 * 待扩散格：一个槽位的当前强度（不可变输入件）。
 *
 * 〔口径〕value 来自 hotcell 的累计权重或计数；负值 / 非有限值在扩散侧按 0 入扩散链，
 * 不向上抛脏值。
 *
 * @property col 列下标；由调用方保证语义正确，越界下标在扩散入口忽略
 * @property row 行下标
 * @property value 格内强度
 */
data class BlurSample(
    val col: Int,
    val row: Int,
    val value: Double,
)
