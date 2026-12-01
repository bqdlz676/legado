package io.legado.app.ui.main

import io.legado.app.data.appDb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 最近出场明细行书名解析（Q-834）：出场记录只存 bookId 不存书名，书名走书架库批量反查。
 *
 * 为什么离主线程：旧实现 `bookLabelOf` 在主线程同步逐条 `getBook`，单次渲染最多 3 次（RECENT_LIMIT=3），
 * 慢设备 / 大库下有 jank。本件把批量查询整体放到 [Dispatchers.IO]，回主线程后的回填与轮次 / 视图闸校验
 * 仍留在 Activity；本件只做纯兜底串计算与后台取数，不持有任何 View / Activity 引用。
 */
object PersonDetailBookLabels {

    /**
     * 兜底串口径与 Q-824 逐字对齐：bookId 空白显「佚名书」；查无 / 空白名显「书#」+ 尾 6 位（短 id 取全串）。
     * 纯字符串计算，不查库；查询未完成 / 失败 / 返回 null 时行首先落本兜底，不出现空书名号《》或字面 null。
     */
    fun fallbackLabel(bookId: String): String {
        if (bookId.isBlank()) return "佚名书"
        return "书#${bookId.takeLast(6)}"
    }

    /**
     * 后台线程批量取书名：调用方先把 bookId 去重，一次 IN 查询取回；返回 bookUrl → 非空书名映射。
     * 异常 / 落空 / 空白名的 id 不在映射内，调用方回落 [fallbackLabel]；入参空列表由调用方先过滤，不打空 IN 查询。
     */
    suspend fun resolve(bookIds: List<String>): Map<String, String> =
        runCatching {
            withContext(Dispatchers.IO) {
                appDb.bookDao.findByBookUrls(bookIds).associate { it.bookUrl to it.name }
            }
        }.getOrElse { emptyMap() }
}
