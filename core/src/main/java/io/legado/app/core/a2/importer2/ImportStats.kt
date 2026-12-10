package io.legado.app.core.a2.importer2

/**
 * 导入管线统计画像：跨多次导入累计完成/失败/跳过/重复各桶，出账冻结只读快照。
 *
 * 为什么统计与单次会话分件：会话快照是即时结论，画像是跨轮累计回显；累计放 [Recorder]，
 * 快照拷出后外部拿不到可变状态，避免上层读到半更新计数。
 */
object ImportStats {

    /**
     * 只读统计快照（不可变纯数据）。
     * @param chunksDone 完成块累计。
     * @param chunksFailed 失败块累计。
     * @param chunksSkipped 续跑沿用跳过块累计（同 assumed 桶）。
     * @param duplicates 判重命中累计。
     * @param assumed 沿用旧结论未重跑的块累计。
     * @param clamped 超上限被钳/拆分的块累计。
     * @param invalid 失败与非法条目累计。
     * @param rollbacks 触发回退点累计。
     */
    data class Snapshot(
        val chunksDone: Int,
        val chunksFailed: Int,
        val chunksSkipped: Int,
        val duplicates: Int,
        val assumed: Int,
        val clamped: Int,
        val invalid: Int,
        val rollbacks: Int,
    ) {
        /** 空基线：无记录各桶归零，避免下游对 null 快照拆字段。 */
        companion object {
            val Empty: Snapshot = Snapshot(0, 0, 0, 0, 0, 0, 0, 0)
        }

        /** 合并两份快照：跨记录器汇总时各桶相加，不丢失败块条目。 */
        fun merge(other: Snapshot): Snapshot = Snapshot(
            chunksDone = chunksDone + other.chunksDone,
            chunksFailed = chunksFailed + other.chunksFailed,
            chunksSkipped = chunksSkipped + other.chunksSkipped,
            duplicates = duplicates + other.duplicates,
            assumed = assumed + other.assumed,
            clamped = clamped + other.clamped,
            invalid = invalid + other.invalid,
            rollbacks = rollbacks + other.rollbacks,
        )
    }

    /** 累计记录器：逐条吃会话回执与判重结论。实例独立累计，勿改全局单例避免串账。 */
    class Recorder {

        private var chunksDone = 0
        private var chunksFailed = 0
        private var chunksSkipped = 0
        private var duplicates = 0
        private var assumed = 0
        private var clamped = 0
        private var invalid = 0
        private var rollbacks = 0

        /** 计入一份会话快照；重复记录会重复计数，去重归调用方。 */
        fun recordSession(session: ImportSession) {
            for (state in session.states.values) {
                when (state) {
                    ChunkState.DONE -> chunksDone++
                    ChunkState.FAILED -> {
                        chunksFailed++
                        invalid++
                    }
                    ChunkState.SKIPPED -> {
                        chunksSkipped++
                        assumed++
                    }
                    ChunkState.PENDING -> Unit
                }
            }
            if (session.rollbackIndex >= 0) rollbacks++
        }

        /** 计入一次判重结论；仅重复命中入 duplicates 桶。 */
        fun recordVerdict(verdict: DuplicateVerdict) {
            if (verdict == DuplicateVerdict.DUPLICATE) duplicates++
        }

        /** 计入一个被上限钳住的块。 */
        fun recordClamped() {
            clamped++
        }

        /** 出只读快照；无记录时各桶归零，不猜均值。 */
        fun snapshot(): Snapshot = Snapshot(
            chunksDone = chunksDone,
            chunksFailed = chunksFailed,
            chunksSkipped = chunksSkipped,
            duplicates = duplicates,
            assumed = assumed,
            clamped = clamped,
            invalid = invalid,
            rollbacks = rollbacks,
        )
    }
}
