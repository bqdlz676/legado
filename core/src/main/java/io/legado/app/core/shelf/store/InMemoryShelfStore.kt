package io.legado.app.core.shelf.store

import io.legado.app.core.shelf.model.ShelfBook

/**
 * 内存书架替身：按 id 去重存储，后写覆盖先写；loadAll 返回不可变副本，供单测与上层预览使用。
 *
 * 〔边界〕这是端口的测试替身，不是生产持久化；不做序列化、不碰文件与数据库。
 * 同 id 在入参列表中重复出现时，列表靠后的条目覆盖靠前的条目。
 */
class InMemoryShelfStore(initial: List<ShelfBook> = emptyList()) : ShelfStore {

    private val byId: LinkedHashMap<String, ShelfBook> = LinkedHashMap()

    init {
        initial.forEach { byId[it.id] = it }
    }

    override fun loadAll(): List<ShelfBook> = byId.values.toList()

    override fun save(books: List<ShelfBook>) {
        byId.clear()
        books.forEach { byId[it.id] = it }
    }
}
