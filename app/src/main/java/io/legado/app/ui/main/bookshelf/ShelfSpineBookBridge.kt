package io.legado.app.ui.main.bookshelf

import io.legado.app.data.entities.Book
import io.legado.app.ui2.shelfpage.state.RawSpineEntry
import io.legado.app.ui2.shelfpage.state.SourceBookRecord
import io.legado.app.ui2.shelfpage.state.ShelfSpineSource

/**
 * Room 书卷 → 书脊原始条目宿主适配（ui2 书脊链的第〇段接线）。
 *
 * 本件只负责把 [Book] 字段拆成 [SourceBookRecord]；进度夹紧 / 未读收敛 / 种子稳定哈希
 * 全部归 [ShelfSpineSource] 纯映射，宿主不抄第二份归一规则。
 *
 * 字段口径回源 Book 实体（HEAD 签名核对）：
 *  - 身份键 `bookUrl`，空白回落 `name`；
 *  - 书名 `name`、作者 `author`；
 *  - 进度 `durChapterIndex / totalChapterNum`；
 *  - 未读章数走 `getUnreadChapterNum()`（实体既有口径，不再本地重算）。
 */
fun Book.toRawSpineEntry(): RawSpineEntry = ShelfSpineSource.entry(
    SourceBookRecord(
        id = bookUrl.ifBlank { name },
        title = name,
        author = author,
        durChapterIndex = durChapterIndex,
        totalChapterNum = totalChapterNum,
        unread = getUnreadChapterNum(),
    ),
)
