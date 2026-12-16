package io.legado.app.help.cloudread

/**
 * 冲突裁决结果（规格 §1「冲突」：最后修改时间戳晚的覆盖早的；不搞 diff 合并）。
 */
enum class LwwChoice {
    /** 本地新（或远端无数据）：本地覆盖远端，推送本地清单。 */
    PUSH_LOCAL,

    /** 远端新：远端覆盖本地，拉取远端清单落库。 */
    PULL_REMOTE,

    /** 时间戳相等：保留本地，不覆盖、不合并。 */
    KEEP_LOCAL,
}

/**
 * 最后写入胜出（Last-Write-Wins）裁决。
 *
 * 口径：
 * - [remoteTs] <= 0：远端不存在该类别数据 → [LwwChoice.PUSH_LOCAL]；
 * - [localTs] > [remoteTs]：本地新 → [LwwChoice.PUSH_LOCAL]；
 * - [remoteTs] > [localTs]：远端新 → [LwwChoice.PULL_REMOTE]；
 * - 两者相等：取本地 → [LwwChoice.KEEP_LOCAL]。
 *
 * 纯函数，不触网、不碰持久化；相等与损坏兜底都收敛到明确分支，无隐式默认。
 */
fun decideLww(localTs: Long, remoteTs: Long): LwwChoice = when {
    remoteTs <= 0L -> LwwChoice.PUSH_LOCAL
    localTs > remoteTs -> LwwChoice.PUSH_LOCAL
    remoteTs > localTs -> LwwChoice.PULL_REMOTE
    else -> LwwChoice.KEEP_LOCAL
}

/**
 * 取较晚时间戳回填落库记录；同戳返回本地值。供拉取 / 推送后条目时间戳收口复用。
 */
fun laterTimestamp(localTs: Long, remoteTs: Long): Long =
    if (remoteTs > localTs) remoteTs else localTs
