package io.legado.app.model

import io.legado.app.constant.AppLog
import io.legado.app.constant.BookType
import io.legado.app.data.appDb
import io.legado.app.data.entities.SearchBook
import io.legado.app.help.book.removeType
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * 自动找书 → 书架的共享落架规则。
 *
 * 为什么单独抽：后台协议动作（findBook）与壳页手动轮次必须走同一份去重 / 封顶 / 落库口径，
 * 避免两套入架规则漂移；本对象不碰界面，只做书架写入。
 */
object AutoTaskBookShelf {

    /** 一轮落架结果：[added] 实际新增入架条数，[skipped] 命中已在架或封顶未入架条数。 */
    data class Result(val added: Int, val skipped: Int)

    /**
     * 按既有书架口径落架：同名同作者已在架则跳过；[limit] > 0 时本轮最多新入架 [limit] 本，
     * [limit] ≤ 0 表示不封顶（封顶可关闭）。单本失败只记日志，不中断整轮。
     */
    suspend fun shelf(books: List<SearchBook>, limit: Int): Result {
        var added = 0
        var skipped = 0
        for (sb in books) {
            currentCoroutineContext().ensureActive()
            runCatching {
                // 先查已在架：同名同作者视为重复，不计入本轮封顶额度。
                if (appDb.bookDao.getBook(sb.name, sb.author) != null) {
                    skipped++
                    return@runCatching
                }
                // 封顶闸门：达到本轮上限后剩余条目跳过，不再写书架。
                if (limit > 0 && added >= limit) {
                    skipped++
                    return@runCatching
                }
                val book = sb.toBook()
                book.removeType(BookType.notShelf)
                if (book.order == 0) book.order = appDb.bookDao.minOrder - 1
                book.save()
                added++
            }.onFailure {
                AppLog.put("自动入架失败：${sb.name}\n${it.localizedMessage}", it)
            }
        }
        return Result(added, skipped)
    }
}
