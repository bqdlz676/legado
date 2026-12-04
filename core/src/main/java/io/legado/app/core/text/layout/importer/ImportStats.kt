package io.legado.app.core.text.layout.importer

/**
 * 导入只读快照：块数、各异常标签次数、平均块字节、重试总次数、完成字节占比。
 *
 * 为什么只读：统计由各层裁决结果一次性汇总，不允许在快照上二次改数，避免进度口径
 * 在流转中漂移；空书与未启动分支用 [Empty] 占位。
 */
data class ImportStats(
    val chunkCount: Int,
    val invalidCount: Int,
    val emptyChunkCount: Int,
    val resplitCount: Int,
    val emptySourceCount: Int,
    val clampedCount: Int,
    val assumedCount: Int,
    val retriedCount: Int,
    val abortedCount: Int,
    val restartCount: Int,
    val lowConfidenceCount: Int,
    val unknownNameCount: Int,
    val noSampleCount: Int,
    val avgChunkBytes: Long,
    val totalRetries: Int,
    val doneRatio: Double,
) {
    companion object {
        /** 空快照：全部计数归零，供空书 / 未启动分支占位。 */
        val Empty: ImportStats = ImportStats(
            chunkCount = 0,
            invalidCount = 0,
            emptyChunkCount = 0,
            resplitCount = 0,
            emptySourceCount = 0,
            clampedCount = 0,
            assumedCount = 0,
            retriedCount = 0,
            abortedCount = 0,
            restartCount = 0,
            lowConfidenceCount = 0,
            unknownNameCount = 0,
            noSampleCount = 0,
            avgChunkBytes = 0L,
            totalRetries = 0,
            doneRatio = 0.0,
        )

        /** 从分块、进度、续跑、编码探测四类裁决结果汇总；不复制上游清单，只取计数。 */
        fun of(
            chunks: List<Chunk>,
            progress: Progress,
            resume: ResumeState,
            probes: List<CharsetProbe>,
        ): ImportStats {
            val avg = if (chunks.isEmpty()) 0L else chunks.sumOf { it.size } / chunks.size
            val ratio = if (progress.totalBytes > 0) {
                progress.doneBytes.toDouble() / progress.totalBytes.toDouble()
            } else {
                0.0
            }
            return ImportStats(
                chunkCount = chunks.size,
                invalidCount = chunks.count { Chunk.Tag.INVALID in it.tags },
                emptyChunkCount = chunks.count { Chunk.Tag.EMPTY_CHUNK in it.tags },
                resplitCount = chunks.count { Chunk.Tag.RESPLIT in it.tags },
                emptySourceCount = if (Progress.Tag.EMPTY_SOURCE in progress.tags) 1 else 0,
                clampedCount = if (Progress.Tag.CLAMPED in progress.tags) 1 else 0,
                assumedCount = assumedTotal(progress, probes),
                retriedCount = if (ResumeState.Tag.RETRIED in resume.tags) 1 else 0,
                abortedCount = if (ResumeState.Tag.ABORTED in resume.tags) 1 else 0,
                restartCount = if (ResumeState.Tag.RESTART in resume.tags) 1 else 0,
                lowConfidenceCount = probes.count { CharsetProbe.Tag.LOW_CONFIDENCE in it.tags },
                unknownNameCount = probes.count { CharsetProbe.Tag.UNKNOWN_NAME in it.tags },
                noSampleCount = probes.count { CharsetProbe.Tag.NO_SAMPLE in it.tags },
                avgChunkBytes = avg,
                totalRetries = resume.retryCount,
                doneRatio = ratio,
            )
        }

        /** assumed 口径合计：进度负字节兜底一次 + 编码未知名兜底各一次。 */
        private fun assumedTotal(progress: Progress, probes: List<CharsetProbe>): Int {
            var n = if (Progress.Tag.ASSUMED in progress.tags) 1 else 0
            n += probes.count { CharsetProbe.Tag.ASSUMED in it.tags }
            return n
        }
    }
}
