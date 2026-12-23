package io.legado.app.core.a2.reading2

/**
 * 阅读进度统计快照（只读不可变，纯 JVM）。
 *
 * 为什么与换算 / 游标分件：统计回答「导航了多少次、夹取多少次、拦截多少次回退」，
 * 是跨会话回显口径；累计内聚在 [Recorder]，出账拷成 [Snapshot]，外部拿不到可变状态。
 */
object ReadingProgressStats {

    /**
     * 只读统计快照（不可变纯数据）。
     *
     * @param navCount 计入的导航 / 换算批次。
     * @param assumedCount 合法落点次数。
     * @param clampedCount 越界被夹取次数。
     * @param invalidCount 输入非法次数。
     * @param rollbackGuardedCount 回退保护拦截次数。
     */
    data class Snapshot(
        val navCount: Int,
        val assumedCount: Int,
        val clampedCount: Int,
        val invalidCount: Int,
        val rollbackGuardedCount: Int,
    )

    /** 全零基线：空批次出账用，无记录时不猜进度、不猜均值。 */
    val EMPTY: Snapshot = Snapshot(0, 0, 0, 0, 0)

    /**
     * 累计记录器：逐条吃进度 / 游标回执，出账时拷成快照。
     * 为什么不用全局单例：每本书的阅读会话独立起止，多份记录互不串账。
     */
    class Recorder {

        private var nav = 0
        private var assumed = 0
        private var clamped = 0
        private var invalid = 0
        private var guarded = 0

        /** 计入一条进度换算回执；三态分别归集，不混桶。 */
        fun recordProgress(outcome: PageProgressMath.ProgressOutcome) {
            nav += 1
            when (outcome) {
                is PageProgressMath.ProgressOutcome.Assumed -> assumed += 1
                is PageProgressMath.ProgressOutcome.Clamped -> clamped += 1
                is PageProgressMath.ProgressOutcome.Invalid -> invalid += 1
            }
        }

        /** 计入一条游标回执；夹取与非法分别归集，成功步进并入 assumed 桶。 */
        fun recordCursor(outcome: ChapterCursor.CursorOutcome) {
            nav += 1
            when (outcome) {
                is ChapterCursor.CursorOutcome.Assumed -> assumed += 1
                is ChapterCursor.CursorOutcome.Clamped -> clamped += 1
                is ChapterCursor.CursorOutcome.Invalid -> invalid += 1
            }
        }

        /** 计入一次回退保护拦截；与普通夹取分桶，便于单独回看误触次数。 */
        fun recordRollbackBlocked() {
            guarded += 1
        }

        /** 是否有过有效导航落点；空记录返回 false。 */
        fun hasValidEntry(): Boolean = assumed + clamped > 0

        /** 出只读快照；无记录时各桶归零，不补猜测值。 */
        fun snapshot(): Snapshot = Snapshot(
            navCount = nav,
            assumedCount = assumed,
            clampedCount = clamped,
            invalidCount = invalid,
            rollbackGuardedCount = guarded,
        )
    }
}
