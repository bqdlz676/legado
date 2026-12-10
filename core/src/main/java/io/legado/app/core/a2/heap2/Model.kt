package io.legado.app.core.a2.heap2

/**
 * 三态标记（包内自声明，不跨包引用）：与既有 a2 各包口径一致。
 *
 * - [PLAIN] 入堆 / 出堆 / 建堆正常，无推定、钳制、非法情形。
 * - [ASSUMED] 兜底推定态：入堆值为纯空白占位，键序按占位条目推定留痕。
 * - [CLAMPED] 越界钳制态：批量建堆超出容量上限，超出条目被钳制丢弃。
 * - [INVALID] 非法输入态：空堆弹出 / 查看越界；建堆容量上限 ≤ 0。回执留痕不入堆。
 */
enum class HeapMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 堆条目：键用于堆序，值为载荷，入堆次序用于同权重保序。
 *
 * @param key 堆序键（小顶堆：键小者先出）
 * @param value 载荷串
 * @param insertSeq 入堆次序（0 起单调递增）；键相等时次序小者先出，保证稳定
 */
data class HeapEntry2(
    val key: Int,
    val value: String,
    val insertSeq: Long,
)

/**
 * 堆状态只读快照：供统计画像件与对账使用。
 *
 * @param size 当前条目数
 * @param peakSize 历史同时在堆峰值
 * @param lastMark 最近一次操作的回执标记
 */
data class HeapState2(
    val size: Int,
    val peakSize: Int,
    val lastMark: HeapMark2,
)
