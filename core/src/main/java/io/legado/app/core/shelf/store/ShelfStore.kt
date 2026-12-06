package io.legado.app.core.shelf.store

import io.legado.app.core.shelf.model.ShelfBook

/**
 * 书架持久化端口：上层（本地库 / 缓存 / 测试替身）实现，领域层只依赖此接口。
 *
 * 〔纯函数与注入边界〕
 * - 本接口只有「全量读取」「全量写回」两个方法；分页、检索、分组由内存索引在 query 包完成，
 *   持久化层不理解查询语义。
 * - 为什么不持协程：接口方法为同步签名；异步落盘、线程切换、错误重试由外层接入层包装，
 *   内核不记忆调度状态，可在纯 JVM 单测里用内存替身跑通全链路。
 * - 出错语义：实现方异常向上抛；ShelfService 在外层兜底，返回未变数据，本端口不定义错误类型。
 */
interface ShelfStore {

    /** 全量读取当前书架条目；返回顺序由实现方决定，调用方不假设次序。 */
    fun loadAll(): List<ShelfBook>

    /** 全量写回整批条目；实现方按 id 覆盖既有条目，未列出的条目视为移除。 */
    fun save(books: List<ShelfBook>)
}
