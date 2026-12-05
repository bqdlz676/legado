package io.legado.app.core.a2.weight2

import kotlin.math.exp

/**
 * 权重归一内核：和归一、最大归一、软最大；负权 / 全零三态标注。
 *
 * 纯函数、不可变入参出参；不读文件、不联网、不持线程、无可变全局。
 * 除零在计算前先做合法性收口；软最大先减最大值平移再取指数，避免 exp 上溢。
 */
object WeightNorm2 {

    /** 标签缺省回退：labels 缺项按位回退 w0、w1…… */
    private fun labelAt(index: Int, labels: List<String>?): String =
        labels?.getOrNull(index) ?: "w$index"

    /** 非法回执占位：归一后权重恒 0.0，保留原始值与位序。 */
    private fun zeroEntries(raw: List<Double>, labels: List<String>?): List<Weight2Entry2> =
        raw.indices.map { i -> Weight2Entry2(labelAt(i, labels), raw[i], 0.0) }

    /**
     * 按模式归一。
     *
     * - SUM：w_i / Σw；MAX：w_i / max w；SOFTMAX：exp(w_i−max) / Σexp。
     * - 空序列 → ASSUMED；任一权重为负 → INVALID；全零向量 → INVALID。
     * - 软最大平移收口记 CLAMPED；SUM / MAX 正常记 PLAIN。
     */
    fun normalize(
        raw: List<Double>,
        labels: List<String>? = null,
        mode: Weight2Mode2,
    ): Weight2Result2 {
        if (raw.isEmpty()) {
            return Weight2Result2(emptyList(), mode, Weight2Mark2.ASSUMED, 0.0, 0.0)
        }
        if (raw.any { it < 0.0 }) {
            return Weight2Result2(
                entries = zeroEntries(raw, labels),
                mode = mode,
                mark = Weight2Mark2.INVALID,
                rawSum = raw.sum(),
                rawMax = raw.maxOrNull() ?: 0.0,
            )
        }

        val sum = raw.sum()
        val max = raw.maxOrNull() ?: 0.0
        if (sum == 0.0) {
            return Weight2Result2(
                entries = zeroEntries(raw, labels),
                mode = mode,
                mark = Weight2Mark2.INVALID,
                rawSum = 0.0,
                rawMax = 0.0,
            )
        }

        val normalized = when (mode) {
            Weight2Mode2.SUM -> raw.map { it / sum }
            Weight2Mode2.MAX -> raw.map { it / max }
            Weight2Mode2.SOFTMAX -> {
                val exps = raw.map { exp(it - max) }
                val expSum = exps.sum()
                exps.map { it / expSum }
            }
        }

        val entries = raw.indices.map { i ->
            Weight2Entry2(labelAt(i, labels), raw[i], normalized[i])
        }
        val mark = when (mode) {
            Weight2Mode2.SOFTMAX -> Weight2Mark2.CLAMPED
            else -> Weight2Mark2.PLAIN
        }
        return Weight2Result2(entries, mode, mark, sum, max)
    }
}
