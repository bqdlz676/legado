package io.legado.app.core.host.pinyingroup

/**
 * 单个首字母分组：letter 为 A–Z 或 '#'；members 为原始成员，ordered 为组内升序排序结果。
 * count 为成员数（整数），与 members.size 保持一致。
 */
data class PinyinGroup(
    val letter: Char,
    val members: List<String>,
    val count: Int,
    val ordered: List<String>
)

/**
 * 分组结果四态契约。
 * Ready：全部条目首字符均可归入 A–Z；Degraded：存在归入 '#' 的未匹配条目；
 * Empty：条目列表为空；Failed：内部不可恢复异常。
 */
sealed class PinyinGroupState {

    abstract val nowMs: Long

    /** 正常分组结果：groupCount 为非空分组数，total 为条目总数 */
    data class Ready(
        val groups: List<PinyinGroup>,
        val groupCount: Int,
        val total: Int,
        override val nowMs: Long
    ) : PinyinGroupState()

    /** 降级：unmatched 为落入 '#' 分组的条目数 */
    data class Degraded(
        val groups: List<PinyinGroup>,
        val groupCount: Int,
        val total: Int,
        val unmatched: Int,
        override val nowMs: Long
    ) : PinyinGroupState()

    /** 空态：条目列表为空 */
    data class Empty(
        val reason: String,
        override val nowMs: Long
    ) : PinyinGroupState()

    /** 失败态：cause 记录不可恢复原因 */
    data class Failed(
        val cause: String,
        override val nowMs: Long
    ) : PinyinGroupState()
}
