package io.legado.app.core.sessionrestore.conflict

// 冲突配额：按胜出快照时间倒序限量保留；max<=0 视为不限制，原样返回，避免误清空冲突列表
object ConflictQuota {

    // 排序键取 winner.updatedAtMs（非本地/远端任一方），保证保留的是最新胜出结果
    fun limit(list: List<SessionConflict>, max: Int): List<SessionConflict> {
        if (max <= 0) return list
        return list.sortedByDescending { it.winner.updatedAtMs }.take(max)
    }
}
