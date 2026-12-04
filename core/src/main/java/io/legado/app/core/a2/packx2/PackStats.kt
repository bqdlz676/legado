package io.legado.app.core.a2.packx2

/**
 * 分包统计只读快照：块数，corrupt / missing / clamped / emptyInput 四类计数，
 * 外加平均块大小。不可变一帧，对账不读到半更新数字。
 */
data class PackStats(
    val chunks: Long,
    val corrupt: Long,
    val missing: Long,
    val clamped: Long,
    val emptyInput: Long,
    val avgChunkSize: Double,
) {

    companion object {
        /** 空基线：各项归零，避免下游对 null 快照拆字段。 */
        val Empty: PackStats = PackStats(0, 0, 0, 0, 0, 0.0)
    }
}

/**
 * 可变累加器：分包后记块与越界收敛，校验后记 corrupt / missing，
 * 空资源单独记 emptyInput。平均块大小在快照时由长度总和除以块数得出；空样本返 0.0。
 */
class PackStatsRecorder {

    private var chunks = 0L
    private var corrupt = 0L
    private var missing = 0L
    private var clamped = 0L
    private var emptyInput = 0L
    private var sizeSum = 0L

    /** 记录一块索引；越界收敛块同时计入 clamped。 */
    fun recordChunk(chunk: Chunk) {
        chunks++
        if (chunk.clamped) clamped++
        sizeSum += chunk.length.coerceAtLeast(0)
    }

    /** 记录一条校验结果；corrupt 与 missing 互斥但分别计数，便于分开对账。 */
    fun recordVerification(result: BlockVerification) {
        if (result.corrupt) corrupt++
        if (result.missing) missing++
    }

    /** 记录一次空资源入参。 */
    fun recordEmptyInput() { emptyInput++ }

    /** 取当前计数只读快照；平均块大小按字节计，空样本为 0.0。 */
    fun snapshot(): PackStats {
        val average = if (chunks == 0L) 0.0 else sizeSum.toDouble() / chunks
        return PackStats(
            chunks = chunks,
            corrupt = corrupt,
            missing = missing,
            clamped = clamped,
            emptyInput = emptyInput,
            avgChunkSize = average,
        )
    }
}
