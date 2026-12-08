package io.legado.app.core.charset.decide

/**
 * 边界兜底：空数组不进入打分链路，直接给出确定结论，不留空白态。
 */
object DecodeFallback {

    /**
     * 空数组直接回 UTF-8 且 reason="empty"；非空样本原样返回 decider 结论。
     */
    fun forBytes(bytes: ByteArray, decider: DecideReport): DecideReport {
        if (bytes.isEmpty()) return DecideReport("UTF-8", 1f, "empty")
        return decider
    }
}
