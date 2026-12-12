package io.legado.app.ui.book.read.ink

import io.legado.app.data.entities.Book
import io.legado.app.help.data.PackMissingHints

/**
 * 阅读页缺包提示接入件。
 *
 * 判定口径归 [PackMissingHints]（清单成员路径归属 + 已装索引）；本件只做阅读页侧
 * 状态装配与跳转出口，不另写匹配规则，避免阅读页各入口各一套判定。
 */
object PackMissingHintConnector {

    /** 阅读页缺包提示状态：无缺口 = [Absent]；命中缺口片 = [Present]。 */
    sealed class PackHintState {
        object Absent : PackHintState()
        data class Present(val packId: String, val reason: String) : PackHintState()
    }

    /**
     * 判定当前书籍是否属于「登记在清单但尚未安装」的数据包。
     * 非本地书 / 内置精选 / 判定异常均回落 [Absent]，不在阅读页抛缺口。
     */
    fun evaluate(book: Book?): PackHintState {
        book ?: return PackHintState.Absent
        val packId = runCatching { PackMissingHints.missingPackForBook(book) }.getOrNull()
            ?: return PackHintState.Absent
        return PackHintState.Present(packId, "本书所在数据包尚未安装，正文可能不完整")
    }

    /** 跳数据馆补齐；发布失败只吞异常，提示自身可见，跳转失败不影响阅读。 */
    fun requestOpenDataStore(packId: String?, reason: String?) =
        PackMissingHints.requestOpenDataStore(packId, reason)
}
