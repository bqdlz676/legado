package io.legado.app.core.a2.wire2

/**
 * 消息帧留痕分支（纯 JVM 内核，零平台依赖）。
 * 为什么长度不符要落成独立枚举而不是抛异常：流上半截帧是网络常态，抛异常会打断整条
 * 接收循环；标 truncated 丢弃该帧后继续扫后续帧，链路才不会被一帧脏数据卡死。
 */
enum class FrameOutcome {
    /** 长度前缀与实收载荷一致，载荷可直接采信。 */
    FRAME_OK,

    /** 声明长度大于实收字节：该帧判截断，丢弃已有半截载荷，不死循环等待补齐。 */
    TRUNCATED,

    /** 声明长度为零：空帧，载荷为空字节串，按独立支路计数。 */
    EMPTY_FRAME,
}

/**
 * 一次帧解析的不可变结果。
 * @param outcome 留痕分支。
 * @param payload 载荷切片；[FrameOutcome.TRUNCATED] 时为实收到的半截字节，不回写缓冲。
 * @param declaredLength 长度前缀声明的载荷字节数；负前缀记 0。
 * @param consumed 本帧在输入缓冲中占用的字节数（含 4 字节头），供游标志前进。
 */
data class FrameResult(
    val outcome: FrameOutcome,
    val payload: ByteArray,
    val declaredLength: Int,
    val consumed: Int,
) {

    /** 空帧基线：四字段归零，供装配端缺帧时对账。 */
    companion object {
        val Empty: FrameResult = FrameResult(FrameOutcome.EMPTY_FRAME, ByteArray(0), 0, 0)
    }
}

/**
 * 长度前缀帧编解码：4 字节大端长度 + 载荷。
 * 为什么选大端：网络序约定大端，跨语言 / 跨端对齐时字节序不用再协商；本层只做切片，
 * 不做校验和、不压缩，那些归传输层。
 */
object FrameCodec {

    /** 长度头固定 4 字节，单帧上限 2^31-1，与 JVM 数组长度口径一致。 */
    const val HEADER_BYTES = 4

    private const val MAX_FRAME = Int.MAX_VALUE

    /** 编码一帧：长度前缀 + 载荷；空载荷编码为空帧头。 */
    fun encode(payload: ByteArray): ByteArray {
        val frame = ByteArray(HEADER_BYTES + payload.size)
        frame[0] = (payload.size ushr 24).toByte()
        frame[1] = (payload.size ushr 16).toByte()
        frame[2] = (payload.size ushr 8).toByte()
        frame[3] = payload.size.toByte()
        payload.copyInto(frame, HEADER_BYTES)
        return frame
    }

    /**
     * 从一段缓冲中顺序解出全部完整帧；末尾不足一帧的残字节留给下次拼接，不判截断。
     * 截断帧只记一次 [FrameOutcome.TRUNCATED] 并停止继续扫描：半截载荷无法对齐下一帧头，
     * 硬拆会把载荷误当头读，越扫越偏。
     */
    fun decode(buffer: ByteArray): List<FrameResult> {
        val results = mutableListOf<FrameResult>()
        var pos = 0
        val total = buffer.size
        while (pos + HEADER_BYTES <= total) {
            val declared = readBigEndianInt(buffer, pos)
            if (declared < 0 || declared > MAX_FRAME) {
                results.add(FrameResult(FrameOutcome.TRUNCATED, ByteArray(0), 0, HEADER_BYTES))
                break
            }
            if (declared == 0) {
                results.add(FrameResult(FrameOutcome.EMPTY_FRAME, ByteArray(0), 0, HEADER_BYTES))
                pos += HEADER_BYTES
                continue
            }
            val available = total - pos - HEADER_BYTES
            if (available < declared) {
                val partial = buffer.copyOfRange(pos + HEADER_BYTES, total)
                results.add(FrameResult(FrameOutcome.TRUNCATED, partial, declared, total - pos))
                break
            }
            val payload = buffer.copyOfRange(pos + HEADER_BYTES, pos + HEADER_BYTES + declared)
            results.add(FrameResult(FrameOutcome.FRAME_OK, payload, declared, HEADER_BYTES + declared))
            pos += HEADER_BYTES + declared
        }
        return results
    }

    private fun readBigEndianInt(bytes: ByteArray, offset: Int): Int {
        return ((bytes[offset].toInt() and 0xFF) shl 24) or
            ((bytes[offset + 1].toInt() and 0xFF) shl 16) or
            ((bytes[offset + 2].toInt() and 0xFF) shl 8) or
            (bytes[offset + 3].toInt() and 0xFF)
    }
}
