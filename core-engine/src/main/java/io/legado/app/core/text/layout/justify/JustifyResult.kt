package io.legado.app.core.text.layout.justify

/**
 * 单槽落点：行内起点 x、字身宽、尾随间隙（混排间隙 + 两端对齐拉伸量）。
 *
 * 〔坐标口径〕x 从版心左沿起算，已含本行左缩进；y 轴与行距归排版调度层，本件不持。
 */
data class SlotLayout(
    val slot: CharSlot,
    val x: Float,
    val width: Float,
    val trailingGap: Float,
)

/**
 * 一行对齐结果：逐字落点 + 行末余量 + 拉伸 / 超限标记。
 *
 * @param slots 逐槽落点，顺序与输入行一致。
 * @param trailingSlack 行末余量 = 本行可用宽 − 已占宽（左缩进 + 字身 + 间隙）；行欠宽时为负。
 * @param stretched 本行是否被两端对齐拉伸过。
 * @param overflow 超限标记：候选位单处拉伸超半字宽，本行放弃拉伸、回退左对齐。
 * @param stretchAmount 本行实际追加的拉伸总量（不含混排间隙）；未拉伸为 0。
 */
data class JustifyResult(
    val slots: List<SlotLayout>,
    val trailingSlack: Float,
    val stretched: Boolean,
    val overflow: Boolean,
    val stretchAmount: Float,
)
