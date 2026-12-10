package io.legado.app.help.data

import io.legado.app.constant.EventBus
import io.legado.app.data.entities.Book
import io.legado.app.help.book.isLocal
import io.legado.app.utils.postEvent
import java.io.File

/**
 * 跳「数据馆」的请求载荷。
 *
 * @param packId 建议补下的数据包片；无法定位到具体片时为 null（数据馆页展示全量即可）。
 * @param reason 可读说明，供数据馆页 / 提示条复用；不参与匹配判定。
 */
data class DataStoreRequest(
    val packId: String?,
    val reason: String?,
)

/**
 * 阅读侧「缺数据」集中判定与跳转出口。
 *
 * 为什么放在 help/data：阅读页只需要问一句「这本书是不是来自一片还没装的数据包」，
 * 判定口径（清单成员路径归属 + 已装索引）归数据层，避免阅读页各入口各写一套匹配规则。
 * 跳转目标页在并行开发，这里只发 [EventBus.OPEN_DATA_STORE] 事件，不引用其类名 / 包名。
 */
object PackMissingHints {

    /**
     * 判断书籍是否属于一片「登记在清单但尚未安装」的 books 数据包。
     *
     * 匹配口径：取 bookUrl 末段文件名，在清单成员路径里找 `books/<文件名>`；
     * 命中片且未装 → 返回该 packId。内置精选（books_bundled，P0）不进清单成员，天然不命中。
     * 非本地书（网络书 / 音源）不按数据包归属判定，返回 null。
     */
    fun missingPackForBook(book: Book): String? {
        if (!book.isLocal) return null
        val fileName = book.bookUrl.substringAfterLast('/').substringAfterLast(File.separator)
        if (fileName.isEmpty()) return null

        val specs = runCatching { DataAssets.manifest.specs }.getOrDefault(emptyList())
        for (spec in specs) {
            val memberHit = spec.memberPaths.any { member ->
                member.startsWith("books/") && member.substringAfterLast('/') == fileName
            }
            if (!memberHit) continue
            val installed = runCatching { DataAssets.store.isInstalled(spec.packId) }.getOrDefault(false)
            if (!installed) return spec.packId
        }
        return null
    }

    /**
     * 发跳转数据馆事件。目标页订阅本事件后自行打开 / 定位；
     * 发布失败只吞掉异常，不抛到阅读链路——提示条自身已可见，跳转失败不影响阅读。
     */
    fun requestOpenDataStore(packId: String?, reason: String?) {
        runCatching { postEvent(EventBus.OPEN_DATA_STORE, DataStoreRequest(packId, reason)) }
    }
}
