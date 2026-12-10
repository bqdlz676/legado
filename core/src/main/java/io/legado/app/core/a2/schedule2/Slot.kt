package io.legado.app.core.a2.schedule2

/** 窗口状态：VALID 合法；ZERO_LEN 起止相等；INVALID 时刻越界。 */
enum class SlotStatus { VALID, ZERO_LEN, INVALID }

/**
 * 半开时段窗口 [startMin, endMin)，单位一日内分钟。
 * inverted 标记原始起止是否倒置过；归一后 startMin ≤ endMin。
 */
data class Slot(
    val startMin: Int,
    val endMin: Int,
    val inverted: Boolean,
    val zeroLen: Boolean,
) {
    /** 半开区间长度（分钟）；零长窗口为 0。 */
    val lengthMinutes: Int get() = endMin - startMin
}

/** 窗口回执：slot 仅 VALID/ZERO_LEN 时非空。 */
data class SlotResult(val status: SlotStatus, val slot: Slot?)

/**
 * 时段窗口构造器：起止越界判 INVALID；相等标 ZERO_LEN；倒置自动归一（交换两端）。
 *
 * 为什么倒置归一而不是判非法：排程配置里手写反起止很常见，交换后窗口仍可用；
 * 倒置事实由 inverted 留痕，上层可追溯配置笔误。
 */
object SlotWindow {

    /** 一日分钟上下界：0 分至 1439 分（23:59）。 */
    const val MIN_MINUTE = 0
    const val MAX_MINUTE = 1439

    fun of(start: Int, end: Int): SlotResult {
        if (start < MIN_MINUTE || start > MAX_MINUTE ||
            end < MIN_MINUTE || end > MAX_MINUTE
        ) {
            return SlotResult(SlotStatus.INVALID, null)
        }
        if (start == end) {
            return SlotResult(
                SlotStatus.ZERO_LEN,
                Slot(start, end, inverted = false, zeroLen = true),
            )
        }
        val inverted = start > end
        val lo = if (inverted) end else start
        val hi = if (inverted) start else end
        return SlotResult(SlotStatus.VALID, Slot(lo, hi, inverted, zeroLen = false))
    }
}
