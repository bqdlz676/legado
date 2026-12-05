package io.legado.app.port

import io.legado.app.core.port.SearchEntryPort
import io.legado.app.core.port.SearchEntryRequest
import io.legado.app.core.port.SearchEntryState

/**
 * [SearchEntryPort] 的生产默认实现（app 接线层；本类是该端口唯一实现类，R4）。
 *
 * 职责边界：只把入口请求映射到既有书架 / 阅读页检索拉起通道，不重写检索词解析、
 * 历史 / 热门 / 联网查询逻辑（R3）。被调件锚点（开写前 grep 命中的真实件）：
 *  - `app/src/main/java/io/legado/app/ui/main/bookshelf/ShelfSearchHandoff.kt:64`
 *    `object ShelfSearchRouter {`；`:73` `fun openShelfSearch(context, key, scope)`。
 *  - `app/src/main/java/io/legado/app/ui/main/MainActivity.kt:144`
 *    `ShelfSearchHandoff.enqueue(key, scope)`。
 *  - `app/src/main/java/io/legado/app/ui/book/read/ReadBookActivity.kt:2282`
 *    `override fun openSearchActivity(searchWord: String?)`。
 *  - `app/src/main/java/io/legado/app/ui/book/read/ReadMenu.kt:557`
 *    `callBack.openSearchActivity(null)`。
 *  - `app/src/main/java/io/legado/app/ui/book/read/SearchMenu.kt:148`
 *    `callBack.openSearchActivity(selectedSearchResult?.query)`。
 *
 * 降级口径：路由回调缺失即返回 opened=false 显式失败态，notice 留痕，不抛异常穿透；
 * 书架槽与阅读槽在本 Adapter 内收敛到同一 Host 标识，不按来源分叉两套宿主。
 *
 * TODO(R3)：既有两路拉起通道尚未在调用侧收敛到同一 Host 注入点（阅读菜单直连回调、
 * 书架走 Router/Handoff）；共享 Host 直挂待后续接线单落实，本件不就地自造宿主路由。
 */
class SearchEntryPortAdapter(
    private val onOpen: (SearchEntryRequest) -> SearchEntryState,
) : SearchEntryPort {

    override fun open(request: SearchEntryRequest): SearchEntryState = onOpen(request)

    /** 入口是否拉起透出；`false` 对应既有路由未就绪的显式失败态。 */
    fun isOpened(state: SearchEntryState): Boolean = state.opened

    /** 共享宿主标识透出；两路来源槽必须同一取值。 */
    fun hostOf(state: SearchEntryState): String = state.host
}
