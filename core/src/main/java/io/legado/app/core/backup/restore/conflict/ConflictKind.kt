package io.legado.app.core.backup.restore.conflict

/**
 * 冲突四态：本地更新、远端更新、两侧都更新、一侧缺失。
 *
 * 为什么枚举化：四类处置口径不同——单边可直接采纳，双边才进时间裁决；用枚举收口，避免裸字符串。
 */
enum class ConflictKind {
    /** 两侧在场，仅本地相对基线有更新。 */
    LOCAL_UPDATED,

    /** 两侧在场，仅远端相对基线有更新。 */
    REMOTE_UPDATED,

    /** 两侧在场且都有更新：需按时间与来源裁决。 */
    BOTH_UPDATED,

    /** 一侧条目缺失；缺失侧无可比内容，不构成双边更新冲突。 */
    ONE_SIDE_MISSING,
}

/**
 * 侧快照：是否在场、相对基线是否改动、更新时刻（毫秒，由接线层注入，不读系统时钟）。
 */
data class SideState(
    val present: Boolean,
    val changed: Boolean,
    val atMs: Long,
) {
    companion object {
        /** 缺省空侧：不在场、未改动、时刻 0。 */
        val ABSENT = SideState(present = false, changed = false, atMs = 0L)
    }
}

/**
 * 据两侧快照判定冲突四态。
 *
 * 任一侧不在场 → [ConflictKind.ONE_SIDE_MISSING]；两侧在场时按改动标记归本地 / 远端 / 双边；
 * 两侧均未改动视为基线一致，落 [ConflictKind.LOCAL_UPDATED] 由本地侧兜底（不抛错）。
 */
fun classifyConflict(local: SideState, remote: SideState): ConflictKind = when {
    !local.present || !remote.present -> ConflictKind.ONE_SIDE_MISSING
    local.changed && remote.changed -> ConflictKind.BOTH_UPDATED
    local.changed && !remote.changed -> ConflictKind.LOCAL_UPDATED
    !local.changed && remote.changed -> ConflictKind.REMOTE_UPDATED
    else -> ConflictKind.LOCAL_UPDATED
}
