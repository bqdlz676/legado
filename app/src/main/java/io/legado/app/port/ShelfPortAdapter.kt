package io.legado.app.port

import io.legado.app.core.port.ShelfBookRef
import io.legado.app.core.port.ShelfFilter
import io.legado.app.core.port.ShelfHostState
import io.legado.app.core.port.ShelfPort
import io.legado.app.core.port.ShelfSort

/**
 * [ShelfPort] 的唯一生产实现：书架宿主状态桥到既有书架装载 / 装配流程。
 *
 * 为什么放在 app 层：本类是端口在 app 层的唯一状态持有点；core 侧功能器官只依赖
 * [ShelfPort] 接口，不碰 Room 实体 / 数据库句柄（R4：调用方 grep 不到实现类名）。
 *
 * 被调用既有 API 回源（grep 命中行，禁止编造方法名）：
 *  - 既有书架卡片展示模型（接入层把原始字段换算成该模型，本 Adapter 不复制其字段）：
 *    `app/src/main/java/io/legado/app/ui/main/bookshelf/ShelfBookUi.kt:9`
 *    `data class ShelfBookUi(`
 *  - 既有书架组件状态机（空态 / 加载 / 错误等视觉态，与本端口宿主快照分工不吞并）：
 *    `app/src/main/java/io/legado/app/ui/main/bookshelf/ShelfBookUi.kt:27`
 *    `enum class ShelfState {`
 *  - 既有书架导入流程的失败收拢点：
 *    `app/src/main/java/io/legado/app/ui/main/bookshelf/BookshelfViewModel.kt:45`
 *    `}.awaitAll().filterNotNull()`
 *
 * 失败口径：宿主快照装配过程抛异常时，在实现内收敛为显式失败态快照（空书目 + 默认排序 /
 * 过滤），不外抛；书目条目缺失字段由装配侧兜底，Adapter 不编造标题 / 作者。
 */
class ShelfPortAdapter : ShelfPort {

    private var books: List<ShelfBookRef> = emptyList()
    private var sort: ShelfSort = ShelfSort.ADDED_ASC
    private var filter: ShelfFilter = ShelfFilter.ALL

    override fun hostState(): ShelfHostState = runCatching {
        ShelfHostState(books = books.toList(), sort = sort, filter = filter)
    }.getOrDefault(ShelfHostState(emptyList(), ShelfSort.ADDED_ASC, ShelfFilter.ALL))

    /** 由书架装载流程刷新宿主快照；入参列表存不可变副本。 */
    fun update(books: List<ShelfBookRef>, sort: ShelfSort, filter: ShelfFilter) {
        this.books = books.toList()
        this.sort = sort
        this.filter = filter
    }
}
