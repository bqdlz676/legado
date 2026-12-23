package io.legado.app.core.host.progressmerge.apply

/** 写回前再次校验的判定原因封闭集合。 */
enum class GuardVerdictReason {
    /** 通过：版本未变、书仍在册、位置未越界。 */
    Ok,

    /** 版本已变：观测版本与当前版本不一致，拒绝覆写（乐观并发拦截）。 */
    VersionChanged,

    /** 书已不在册：当前书库无此书，拒绝写回。 */
    MissingBook,

    /** 位置越界：章序或下标超出给定边界。 */
    OutOfBounds,
}

/** 校验回执：是否放行 + 原因 + 说明文本。 */
data class GuardVerdict(
    val pass: Boolean,
    val reason: GuardVerdictReason,
    val message: String,
)

/**
 * 写回前守卫：落表前再校验一次，避免合并结论被并发改动 / 缺书 / 越界污染。
 * 纯 JVM；边界缺失（maxChapter < 0 / maxOffset < 0）视为该边界不设限，
 * 避免「章数未知」被误判成越界而全盘拒写。
 */
class ApplyGuard {

    /**
     * 校验一条待写回条目。判定顺序：版本 → 在册 → 越界，命中首个失败原因即返回。
     *
     * @param entry 待写回条目。
     * @param currentVersion 当前在册批次版本。
     * @param bookExists 书是否仍在册。
     * @param maxChapter 当前书最大章序；<0 表示章界未知不校验。
     * @param maxOffset 当前章最大字符下标；<0 表示下标界未知不校验。
     */
    fun check(
        entry: PlanEntry,
        currentVersion: Long,
        bookExists: Boolean,
        maxChapter: Int,
        maxOffset: Int,
    ): GuardVerdict {
        val r = entry.record
        if (entry.observedVersion != currentVersion) {
            return GuardVerdict(
                false,
                GuardVerdictReason.VersionChanged,
                "版本已变：观测 ${entry.observedVersion}，当前 $currentVersion",
            )
        }
        if (!bookExists) {
            return GuardVerdict(
                false,
                GuardVerdictReason.MissingBook,
                "书 ${r.normalizedBookId} 不在册",
            )
        }
        val chapterOk = maxChapter < 0 || r.chapter in 0..maxChapter
        val offsetOk = maxOffset < 0 || r.charOffset in 0..maxOffset
        if (!chapterOk || !offsetOk) {
            return GuardVerdict(
                false,
                GuardVerdictReason.OutOfBounds,
                "位置越界：章 ${r.chapter} / 下标 ${r.charOffset}，界 $maxChapter / $maxOffset",
            )
        }
        return GuardVerdict(true, GuardVerdictReason.Ok, "校验通过")
    }
}
