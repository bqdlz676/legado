package io.legado.app.core.fontsubset.missfall

/**
 * 全缺标记留痕：对裁决结果补缺字标记与注入时间戳（纯 JVM，不读系统钟）。
 *
 * 〔规则〕
 *  - 时间一律由调用方以 nowMs 入参注入，回执 recordedAtMs 原样回传；本件禁止取系统当前时刻。
 *  - 全缺态才打缺字标记并留痕；部分缺只列清单；全覆盖不打标记。标记只作诊断 / 展示回显，
 *    不把缺字画成空白；真实替代字形归装配层。
 */
object MissMark {

    /** 缺字标记（U+25A1 方框）：与既有 font 包标记同形，本包按 FQN 自持常量，不跨包引用。 */
    const val MISSING_MARK: String = "□"

    /**
     * 标记回执（不可变）。
     *
     * @property verdict 回填时间戳后的原裁决；全缺态已盖注入时间。
     * @property markedAll 是否为全缺态并已打全缺标记。
     * @property mark 缺字标记；非全缺态为空串。
     * @property recordedAtMs 回传注入的 nowMs，与入参逐位一致。
     */
    data class MarkReport(
        val verdict: MissVerdict,
        val markedAll: Boolean,
        val mark: String,
        val recordedAtMs: Long,
    )

    /** 按裁决态分派标记；InsufficientData 原样回传，时间戳照注入值留痕。 */
    fun mark(verdict: MissVerdict, nowMs: Long): MarkReport {
        return when (verdict) {
            is MissVerdict.AllMissing -> {
                val stamped = verdict.copy(recordedAtMs = nowMs)
                MarkReport(stamped, markedAll = true, mark = MISSING_MARK, recordedAtMs = nowMs)
            }
            is MissVerdict.PartiallyMissing -> MarkReport(verdict, markedAll = false, mark = "", recordedAtMs = nowMs)
            is MissVerdict.AllCovered -> MarkReport(verdict, markedAll = false, mark = "", recordedAtMs = nowMs)
            is MissVerdict.InsufficientData -> MarkReport(verdict, markedAll = false, mark = "", recordedAtMs = nowMs)
        }
    }
}
