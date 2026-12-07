package io.legado.app.core.host.bookdetail.model

/**
 * 详情页角标档位。同一时刻只显示一个，按 [BookBadge.select] 优先级收口。
 *
 * 优先级（数小者先显示）：[UPDATE]（有待读更新，待办提醒最强）> [LOCAL]（本地数据源标识）
 * > [FINISHED]（书籍连载完结）> [ONGOING]（连载中）> [NONE]（无可显示角标）。
 */
enum class BadgeKind {
    UPDATE,
    LOCAL,
    FINISHED,
    ONGOING,
    NONE,
}

/**
 * 书籍详情·角标快照（不可变）。
 *
 * @property kind 角标档位；[BadgeKind.NONE] 时 [label] 为空串。
 * @property label 展示文案，如「更新 3 章」「本地」「已完结」「连载中」。
 */
data class BookBadge(val kind: BadgeKind, val label: String) {

    companion object {
        /** 优先级表：数字越小优先级越高；仅供排序与核验，不对外暴露可变结构。 */
        private val PRIORITY: Map<BadgeKind, Int> = mapOf(
            BadgeKind.UPDATE to 1,
            BadgeKind.LOCAL to 2,
            BadgeKind.FINISHED to 3,
            BadgeKind.ONGOING to 4,
            BadgeKind.NONE to 99,
        )

        /**
         * 按优先级挑出唯一角标。
         *
         * 判据：
         * ① [flags] 的 [BookFlags.hasUpdate] 为真且 [updateCount] > 0 → [BadgeKind.UPDATE]，
         *    文案「更新 N 章」；updateCount <= 0 不算有待读更新。
         * ② 否则 [BookFlags.localCached] 为真 → [BadgeKind.LOCAL]。
         * ③ 否则按 [status] 原文归一：含「完结」→ [BadgeKind.FINISHED]，含「连载」→ [BadgeKind.ONGOING]。
         * ④ 都不命中 → [BadgeKind.NONE]，空文案。
         *
         * @param flags 书架与缓存标记。
         * @param status 书籍连载状态原始串，可空。
         * @param updateCount 待读更新章数；<=0 不触发更新角标。
         */
        fun select(flags: BookFlags, status: String?, updateCount: Int): BookBadge {
            if (flags.hasUpdate && updateCount > 0) {
                return BookBadge(BadgeKind.UPDATE, "更新 $updateCount 章")
            }
            if (flags.localCached) {
                return BookBadge(BadgeKind.LOCAL, "本地")
            }
            val normalized = status?.trim().orEmpty()
            return when {
                normalized.contains("本地") -> BookBadge(BadgeKind.LOCAL, "本地")
                normalized.contains("完结") -> BookBadge(BadgeKind.FINISHED, "已完结")
                normalized.contains("连载") -> BookBadge(BadgeKind.ONGOING, "连载中")
                else -> BookBadge(BadgeKind.NONE, "")
            }
        }
    }

    /** 本档位优先级；数字越小越先显示。 */
    fun priority(): Int = PRIORITY.getValue(kind)
}
