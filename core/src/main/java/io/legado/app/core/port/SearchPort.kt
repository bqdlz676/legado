package io.legado.app.core.port

/**
 * 检索端口（FU-223：按关键词 + 范围 + 页码取一页结果；超时给部分结果）。
 *
 * 为什么需要它：检索编排若直绑书源协程池 / DAO，纯 JVM 单测就要起网络 / 落库才能跑。
 * 本端口把单页检索抽象出去：生产实现桥到仓内既有检索编排件，测试实现落内存表。
 *
 * 超时口径：某一路书源超时 / 中断时，本端口不抛异常收口整页；已采到的条目作为
 * [SearchPage.items] 返回，且 [SearchPage.partial] 置 `true` 标明这是部分结果；
 * 整页正常收口（含空结果）时 `partial` 为 `false`。
 *
 * 单位与参数顺序：
 *  - [query] 入参顺序固定为 `q, scope, page`；
 *  - `page` 是 1 起的页码下标，不是 0 起数组下标；
 *  - `scope` 为检索范围标识（书源分组 / 范围 key），调用方只透传。
 *
 * 失败口径：无结果返回空列表；超时 / 中断返回已采条目并置 `partial=true`。
 * 零平台包依赖（不引用 android / androidx / ui 包）。
 */
interface SearchPort {

    /**
     * 检索一页。
     *
     * @param q 检索关键词；归一化由调用方前置完成，本入参为待检索词。
     * @param scope 检索范围标识（书源分组 / 范围 key）。
     * @param page 待取页码（1 起）。
     */
    fun query(q: String, scope: String, page: Int): SearchPage
}

/**
 * 一页检索结果（纯数据，不携平台句柄）。
 *
 * @property items 本页命中条目；超时分支为已采到的部分条目。
 * @property page 本页页码（1 起），与入参同值。
 * @property partial `true` = 超时 / 中断收口的部分结果；`false` = 整页正常收口或空结果。
 */
data class SearchPage(
    val items: List<SearchHit>,
    val page: Int,
    val partial: Boolean,
)

/**
 * 单条命中条目。
 *
 * @property bookId 书籍唯一标识。
 * @property title 书名。
 * @property author 作者。
 */
data class SearchHit(
    val bookId: String,
    val title: String,
    val author: String,
)
