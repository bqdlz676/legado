package io.legado.app.core.sync.delta.clock

/**
 * 冲突时钟裁决结果（sealed 五态；每分支携带胜出侧、落后侧重拉标记与非空理由）。
 *
 * 为什么 sealed：裁决分支可穷举——本地胜、远端胜、同号来源优先、缺版本号冲突、非法快照；
 * 上层逐态消费，禁止用 `null` 或裸布尔兜底。
 */
sealed class ClockResult {

    /** 本地版本领先：[winner] 为本地，[loser] 为远端且标记 [loserNeedsPull]（落后侧需重拉）。 */
    data class LocalWins(
        val winner: ClockSide,
        val loser: ClockSide,
        val loserNeedsPull: Boolean,
        val notes: List<ClockNote>,
        val reason: String,
    ) : ClockResult()

    /** 远端版本领先：[winner] 为远端，[loser] 为本地且标记 [loserNeedsPull]（落后侧需重拉）。 */
    data class RemoteWins(
        val winner: ClockSide,
        val loser: ClockSide,
        val loserNeedsPull: Boolean,
        val notes: List<ClockNote>,
        val reason: String,
    ) : ClockResult()

    /** 同号裁决：双侧版本号相同，按来源优先取本地为 [winner]；同号不判任何一侧落后。 */
    data class SameVersionWins(
        val winner: ClockSide,
        val notes: List<ClockNote>,
        val reason: String,
    ) : ClockResult()

    /** 缺版本号兜底为冲突：任一侧版本号为 null，不自动裁决；[reasons] 逐条列出缺失侧。 */
    data class MissingVersionConflict(
        val reasons: List<String>,
        val notes: List<ClockNote>,
    ) : ClockResult()

    /** 非法快照：entityId 空白，无法定位实体，拒绝裁决。 */
    data class InvalidEntity(val reason: String) : ClockResult()
}

/**
 * 裁决过程留痕项；枚举可穷举，便于单测逐分支断言。
 */
enum class ClockNote {
    /** 本地版本落后于远端，本地侧需重拉。 */
    LocalBehindNeedsPull,

    /** 远端版本落后于本地，远端侧需重拉。 */
    RemoteBehindNeedsPull,

    /** 双侧版本号相同，按来源优先（本地胜）兜底裁决。 */
    SameVersionSourceTiebreak,

    /** 本地版本号缺失。 */
    MissingLocalVersion,

    /** 远端版本号缺失。 */
    MissingRemoteVersion,
}
