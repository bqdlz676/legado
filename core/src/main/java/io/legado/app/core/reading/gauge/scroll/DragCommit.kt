package io.legado.app.core.reading.gauge.scroll

/**
 * 拖动提交档位：提交带最终进度，取消回原位；不可变纯数据。
 *
 * 〔口径〕
 * - [CommitKind.COMMIT]：采用拖动终点比值；[CommitKind.CANCEL]：终点回到起点比值。
 * - 两端比值非有限按 0，有限值钳 [0,1]；[resolvedRatio] 按档位给出最终落位比值。
 * - 本层不碰持久化，回写书架 / 阅读态由上层接线。
 */
enum class CommitKind { COMMIT, CANCEL }

data class DragCommit(
    val kind: CommitKind,
    val fromRatio: Double,
    val toRatio: Double,
) {

    /** 档位落位比值：提交取终点，取消回起点；均钳 [0,1]。 */
    val resolvedRatio: Double
        get() = when (kind) {
            CommitKind.COMMIT -> toRatio.coerceIn(0.0, 1.0)
            CommitKind.CANCEL -> fromRatio.coerceIn(0.0, 1.0)
        }

    companion object {
        /** 提交：起点 + 拖动终点；脏值两端各自钳制。 */
        fun commit(from: Double, to: Double): DragCommit {
            val f = if (from.isFinite()) from.coerceIn(0.0, 1.0) else 0.0
            val t = if (to.isFinite()) to.coerceIn(0.0, 1.0) else 0.0
            return DragCommit(CommitKind.COMMIT, f, t)
        }

        /** 取消：终点回起点；脏起点按 0。 */
        fun cancel(from: Double): DragCommit {
            val f = if (from.isFinite()) from.coerceIn(0.0, 1.0) else 0.0
            return DragCommit(CommitKind.CANCEL, f, f)
        }
    }
}
