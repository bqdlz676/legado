package io.legado.app.core.sync.delta.clock

/**
 * 冲突时钟裁决策略（版本向量式：按实体双侧版本号比较，纯 JVM 内核，零平台依赖）。
 *
 * 裁决口径：
 * 1. 同实体本地 / 远端版本号比较：号高者胜；
 * 2. 同号取来源优先——本地优先于远端（确定性兜底，不依赖远端响应次序）；
 * 3. 落后侧标记需重拉：胜者确定后，负者侧置 [loserNeedsPull]，供上层发起重拉；
 * 4. 缺版本号兜底为冲突：任一侧版本号为 null，不自动裁决，进入冲突分支留痕。
 *
 * 边界口径：entityId 空白走 [ClockResult.InvalidEntity]；时间戳只从入参携带，本件不读系统时钟、
 * 不联网、不起线程。
 */
object ConflictClock {

    /**
     * 裁决一条实体的双侧版本快照。
     *
     * @param record 双侧版本快照；见 [VersionRecord] 字段口径。
     * @return sealed 裁决结果，见 [ClockResult] 各分支定义。
     */
    fun adjudicate(record: VersionRecord): ClockResult {
        // 边界分支一：实体标识空白，无法定位，拒绝裁决，不猜实体。
        if (record.entityId.isBlank()) {
            return ClockResult.InvalidEntity(
                "entityId 为空白，无法定位实体，拒绝版本裁决",
            )
        }

        // 边界分支二：缺版本号兜底为冲突。逐条收集缺失侧，双侧都缺时原因并存，不静默补 0。
        val reasons = mutableListOf<String>()
        val notes = mutableListOf<ClockNote>()
        if (record.localVersion == null) {
            reasons += "本地版本号缺失（localVersion=null），缺版本号兜底为冲突"
            notes += ClockNote.MissingLocalVersion
        }
        if (record.remoteVersion == null) {
            reasons += "远端版本号缺失（remoteVersion=null），缺版本号兜底为冲突"
            notes += ClockNote.MissingRemoteVersion
        }
        if (reasons.isNotEmpty()) {
            return ClockResult.MissingVersionConflict(
                reasons = reasons.toList(),
                notes = notes.toList(),
            )
        }

        // 取非空版本号：上面已兜底 null，此处断言式解包避免空传播。
        val local = record.localVersion!!
        val remote = record.remoteVersion!!

        return when {
            // 本地版本领先：远端为落后侧，标记需重拉。
            local > remote -> ClockResult.LocalWins(
                winner = ClockSide.Local,
                loser = ClockSide.Remote,
                loserNeedsPull = true,
                notes = listOf(ClockNote.RemoteBehindNeedsPull),
                reason = "本地版本 $local 高于远端版本 $remote，本地胜，远端需重拉",
            )
            // 远端版本领先：本地为落后侧，标记需重拉。
            remote > local -> ClockResult.RemoteWins(
                winner = ClockSide.Remote,
                loser = ClockSide.Local,
                loserNeedsPull = true,
                notes = listOf(ClockNote.LocalBehindNeedsPull),
                reason = "远端版本 $remote 高于本地版本 $local，远端胜，本地需重拉",
            )
            // 同号：来源优先取本地；同号互不为落后，不置重拉标记。
            else -> ClockResult.SameVersionWins(
                winner = ClockSide.Local,
                notes = listOf(ClockNote.SameVersionSourceTiebreak),
                reason = "双侧版本号同为 $local，同号取来源优先：本地胜，两侧均不判落后",
            )
        }
    }
}
