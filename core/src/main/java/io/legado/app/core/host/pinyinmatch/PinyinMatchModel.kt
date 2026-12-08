package io.legado.app.core.host.pinyinmatch

/**
 * 索引串与用户输入的匹配结果四态契约。
 * Ready：正常判定命中与否；Degraded：输入空白被折叠/归一化后参与匹配；
 * Empty：索引串或查询串为空白；Failed：内部不可恢复异常。
 * 命中位置 position 从 0 起计，未命中为 -1；连续匹配长度 matchLength 为整数，未命中为 0。
 */
sealed class PinyinMatchState {

    abstract val nowMs: Long

    /** 匹配判定结果：hit 是否命中，position 首次命中起点，matchLength 连续匹配长度 */
    data class Ready(
        val index: String,
        val query: String,
        val hit: Boolean,
        val position: Int,
        val matchLength: Int,
        val tokenCount: Int,
        override val nowMs: Long
    ) : PinyinMatchState()

    /** 降级：查询中的连续空白/首尾空白已折叠，note 记录归一化说明 */
    data class Degraded(
        val index: String,
        val query: String,
        val note: String,
        val tokenCount: Int,
        override val nowMs: Long
    ) : PinyinMatchState()

    /** 空态：索引串或查询串为空白 */
    data class Empty(
        val reason: String,
        override val nowMs: Long
    ) : PinyinMatchState()

    /** 失败态：cause 记录不可恢复原因 */
    data class Failed(
        val cause: String,
        override val nowMs: Long
    ) : PinyinMatchState()
}
