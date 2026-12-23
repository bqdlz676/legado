package io.legado.app.core.shelf.query

import io.legado.app.core.shelf.model.ShelfBook
import io.legado.app.core.shelf.model.ShelfPage
import io.legado.app.core.shelf.model.ShelfQuery
import io.legado.app.core.shelf.store.ShelfIndex
import io.legado.app.core.shelf.store.ShelfStore

/**
 * 书架领域门面：对上暴露刷新 / 查询 / 新增更新 / 移除四个方法，对内委托 store 端口与内存索引。
 *
 * 〔纯函数与注入边界〕
 * - 持久化依赖 [ShelfStore] 接口注入；本类不 new 任何平台类型，可在纯 JVM 单测里装配内存替身。
 * - 不持协程：方法全部同步签名；异步加载、加载态、节流由外层接入层编排，门面不记忆调度状态。
 * - 出错不抛异常：store 调用被兜底包裹，失败时返回未变数据（刷新返回上一批快照，查询返回空页），
 *   不在内核打日志、不弹文案；质量债由接入层观察。
 */
class ShelfService(private val store: ShelfStore) {

    /** 上一批成功读取的快照：store 失败时作为未变数据回落。 */
    private var snapshot: List<ShelfBook> = emptyList()

    /** 全量刷新：从 store 重读当前书架；store 出错时返回上一批快照（首次失败返回空表）。 */
    fun refresh(): List<ShelfBook> = runCatching {
        val loaded = store.loadAll()
        snapshot = loaded
        loaded
    }.getOrDefault(snapshot)

    /** 按条件查询：先以当前批次建索引，再走引擎过滤 / 排序 / 分页；出错返回空页。 */
    fun query(q: ShelfQuery): ShelfPage = runCatching {
        val books = store.loadAll()
        ShelfQueryEngine(ShelfIndex(books)).run(q)
    }.getOrDefault(ShelfPage(emptyList(), 0, false))

    /** 新增或更新：条目先 normalized 归一，再按 id 覆盖写回；归一后写盘，脏数据不落库。 */
    fun upsert(book: ShelfBook) {
        runCatching {
            val normalized = book.normalized()
            val current = store.loadAll().toMutableList()
            val idx = current.indexOfFirst { it.id == normalized.id }
            if (idx >= 0) current[idx] = normalized else current.add(normalized)
            store.save(current)
            snapshot = current
        }
    }

    /** 按 id 移除：未列出即移除；store 出错时维持现状不变。 */
    fun remove(id: String) {
        runCatching {
            val current = store.loadAll().filterNot { it.id == id }
            store.save(current)
            snapshot = current
        }
    }
}
