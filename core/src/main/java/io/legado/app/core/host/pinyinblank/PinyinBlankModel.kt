package io.legado.app.core.host.pinyinblank

/**
 * 空态类别：条目为空 / 查询输入为空 / 无命中；None 表示非空态（命中正常分支）。
 */
enum class BlankKind {
    EntryEmpty,
    QueryEmpty,
    NoHit,
    None
}

/**
 * 空态文案结果四态契约。
 * Ready：命中正常分支，返回文案键与建议；Degraded：文案键未登记，回退通用建议；
 * Empty：三类空态之一，携带类别、文案键与建议；Failed：内部不可恢复异常。
 * 文案键为稳定标识，建议文案随键查表得到；不使用 null 兜底。
 */
sealed class PinyinBlankState {

    abstract val nowMs: Long

    /** 正常分支：copyKey 为文案键，suggestion 为面向用户的建议 */
    data class Ready(
        val copyKey: String,
        val suggestion: String,
        override val nowMs: Long
    ) : PinyinBlankState()

    /** 降级：copyKey 未在文案表登记，fallback 为通用回退建议 */
    data class Degraded(
        val copyKey: String,
        val fallback: String,
        override val nowMs: Long
    ) : PinyinBlankState()

    /** 空态：kind 区分类别，copyKey 为文案键，suggestion 为对应建议 */
    data class Empty(
        val kind: BlankKind,
        val copyKey: String,
        val suggestion: String,
        override val nowMs: Long
    ) : PinyinBlankState()

    /** 失败态：cause 记录不可恢复原因 */
    data class Failed(
        val cause: String,
        override val nowMs: Long
    ) : PinyinBlankState()
}
