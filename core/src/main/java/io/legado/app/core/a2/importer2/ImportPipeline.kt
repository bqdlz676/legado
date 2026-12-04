package io.legado.app.core.a2.importer2

import java.security.MessageDigest

/** 分块状态：待跑、完成、失败、跳过（续跑沿用旧结论，本轮未重跑）。 */
enum class ChunkState { PENDING, DONE, FAILED, SKIPPED }

/** 导入块：下标、字节数、内容摘要。摘要用于重跑时比对块内容是否漂移。 */
data class ImportChunk(val index: Int, val size: Int, val checksum: String)

/**
 * 导入会话快照：源标识、块表、游标、回退点、失败块表、逐块状态。
 *
 * 为什么不可变：每次推进产新会话，避免调用方读到半更新游标；回退点只记最近连续完成块，
 * 失败块之前已落盘的块不必回滚，重跑从失败块续。
 */
data class ImportSession(
    val sourceId: String,
    val chunks: List<ImportChunk>,
    val cursor: Int,
    val rollbackIndex: Int,
    val failedIndexes: List<Int>,
    val states: Map<Int, ChunkState>,
)

/**
 * 导入管线：分块推进、失败留痕、续跑跳过已完成块。
 *
 * 为什么状态机纯函数不碰 IO：块读取与落盘归装配层，本层只回答「下一块跑哪块、失败退到哪」，
 * 便于在纯 JVM 下复算续跑与回退口径。
 */
object Importer {

    /** 单块字节上限兜底；规格未给具体数值，集中于此，接线层可参数覆盖。 */
    const val DEFAULT_CHUNK_BYTES_LIMIT: Long = 4L * 1024 * 1024

    /** 块内容摘要：SHA-256 小写十六进制；空字节有确定摘要。 */
    fun checksum(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    /** 开新会话：游标在首块，回退点 -1（尚无已落盘块），状态全待跑。 */
    fun start(sourceId: String, chunks: List<ImportChunk>): ImportSession {
        val states = chunks.associate { it.index to ChunkState.PENDING }
        return ImportSession(
            sourceId = sourceId,
            chunks = chunks,
            cursor = 0,
            rollbackIndex = -1,
            failedIndexes = emptyList(),
            states = states,
        )
    }

    /** 标记块完成；游标推进到首个未完成块，回退点刷新为最近连续完成块。 */
    fun markDone(session: ImportSession, index: Int): ImportSession {
        val states = session.states + (index to ChunkState.DONE)
        val cursor = firstNotDone(states, session.chunks.size)
        return session.copy(
            cursor = cursor,
            rollbackIndex = contiguousDone(states),
            states = states,
        )
    }

    /** 标记块失败；失败块入表，游标留在该块等待重试，回退点不前移。 */
    fun markFailed(session: ImportSession, index: Int): ImportSession {
        val states = session.states + (index to ChunkState.FAILED)
        val failed = if (index in session.failedIndexes) session.failedIndexes else session.failedIndexes + index
        return session.copy(
            cursor = index,
            failedIndexes = failed,
            states = states,
        )
    }

    /**
     * 续跑：已完成块转 SKIPPED（沿用旧结论，计 assumed），游标回到首个待跑/失败块。
     * 已失败块不跳过，必须重跑。
     */
    fun resume(session: ImportSession): ImportSession {
        val states = session.states.mapValues { (_, state) ->
            if (state == ChunkState.DONE) ChunkState.SKIPPED else state
        }
        val cursor = states.entries.firstOrNull { it.value == ChunkState.PENDING || it.value == ChunkState.FAILED }?.key
            ?: session.chunks.size
        return session.copy(cursor = cursor, states = states)
    }

    /** 取下一个待跑块；无待跑块返 null，不抛越界。 */
    fun nextPending(session: ImportSession): ImportChunk? =
        session.chunks.firstOrNull { session.states[it.index] == ChunkState.PENDING }

    /** 是否全部完成：无待跑、无失败块。 */
    fun isComplete(session: ImportSession): Boolean =
        session.states.values.all { it == ChunkState.DONE || it == ChunkState.SKIPPED }

    /** 单块是否超字节上限；超上限属 clamped，由装配层决定拆块还是拒收。 */
    fun isOversized(size: Long, limit: Long = DEFAULT_CHUNK_BYTES_LIMIT): Boolean = size > limit

    /** 首个非完成块下标；全部完成返块表长度。 */
    private fun firstNotDone(states: Map<Int, ChunkState>, count: Int): Int {
        for (i in 0 until count) {
            if (states[i] != ChunkState.DONE) return i
        }
        return count
    }

    /** 从 0 起连续完成的最后一块下标；开头未完成为 -1。 */
    private fun contiguousDone(states: Map<Int, ChunkState>): Int {
        var rollback = -1
        var i = 0
        while (states[i] == ChunkState.DONE) {
            rollback = i
            i++
        }
        return rollback
    }
}
