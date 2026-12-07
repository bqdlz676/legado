package io.legado.app.core.host.pinyinindex

/**
 * 拼音首字母索引结果四态契约。
 * Ready：全部字符均可解析；Degraded：含未收录字符，原字符保留并计入降级；
 * Empty：源串为空白；Failed：处理过程抛出不可恢复异常。
 * 不使用 null 兜底，所有分支均落到显式状态；时间由 nowMs 入参透传。
 */
sealed class PinyinIndexState {

    abstract val nowMs: Long

    /** 正常出索引串：charCount 为源串字符数（整数） */
    data class Ready(
        val source: String,
        val index: String,
        val charCount: Int,
        override val nowMs: Long
    ) : PinyinIndexState()

    /** 降级：部分汉字未收录，索引串对应位置保留原字符；unresolvedSample 仅取前若干个 */
    data class Degraded(
        val source: String,
        val index: String,
        val unresolvedCount: Int,
        val unresolvedSample: String,
        override val nowMs: Long
    ) : PinyinIndexState()

    /** 空态：源串为空白 */
    data class Empty(
        val reason: String,
        override val nowMs: Long
    ) : PinyinIndexState()

    /** 失败态：cause 记录不可恢复原因，不对外抛异常 */
    data class Failed(
        val cause: String,
        override val nowMs: Long
    ) : PinyinIndexState()
}
