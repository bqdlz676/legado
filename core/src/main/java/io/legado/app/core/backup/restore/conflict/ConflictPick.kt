package io.legado.app.core.backup.restore.conflict

/** 裁决来源：本地本机记录 / 远端对端记录。 */
enum class PickSource { LOCAL, REMOTE }

/**
 * 待裁决候选（不可变）。
 *
 * @param entity 实体名；第三级并列裁决的兜底键。
 * @param source 候选来源。
 * @param updatedAtMs 更新时刻（毫秒，入参注入，不读时钟）。
 */
data class PickCandidate(
    val entity: String,
    val source: PickSource,
    val updatedAtMs: Long,
)

/**
 * 冲突挑选：较新者优先；同刻按来源优先级（本地优先）；仍并列按实体名字典序，再并列取本地。
 *
 * 为什么三级兜底：时刻可同刻（毫秒粒度同写），来源优先级是确定性第二键；实体名做第三键，
 * 保证任何输入组合两次裁决结果一致，不靠随机、不靠系统时钟。
 */
object ConflictPick {

    /** 来源优先级：数值小者优先；同刻本地压远端。 */
    private fun PickSource.priority(): Int = when (this) {
        PickSource.LOCAL -> 0
        PickSource.REMOTE -> 1
    }

    /** 比较链：时刻新者在前 → 来源优先级 → 实体名字典序。 */
    private val comparator: Comparator<PickCandidate> = compareBy(
        { -it.updatedAtMs },
        { it.source.priority() },
        { it.entity },
    )

    /** 返回胜出候选。 */
    fun winner(local: PickCandidate, remote: PickCandidate): PickCandidate =
        if (comparator.compare(local, remote) <= 0) local else remote

    /** 返回败选候选。 */
    fun loser(local: PickCandidate, remote: PickCandidate): PickCandidate =
        if (winner(local, remote) === local) remote else local
}
