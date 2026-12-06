package io.legado.app.core.reading.mark

import io.legado.app.core.reading.model.ReadingBookmark

/**
 * 书签存储抽象：按书隔离的增 / 查 / 删。
 *
 * 接口只定契约，不绑持久化介质；内存实现供单测与会话内临时态，落库实现由存储层另单
 * 接。所有方法同步返回，本层不引入协程 / IO；返回列表为不可变副本，调用方改不动内部态。
 */
interface BookmarkStore {

    /** 取某本书的全部书签，按章号、章内偏移升序；无书签返空列表。 */
    fun list(bookId: String): List<ReadingBookmark>

    /** 写入一条书签；同章同偏移的旧书签被覆盖（去重口径见内存实现）。 */
    fun add(bookId: String, b: ReadingBookmark)

    /** 按书签 id 删除某本书内的对应条目；不存在则静默无事。 */
    fun remove(bookId: String, id: String)
}
