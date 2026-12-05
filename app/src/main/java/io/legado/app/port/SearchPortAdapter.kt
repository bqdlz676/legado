package io.legado.app.port

import io.legado.app.core.port.SearchPage
import io.legado.app.core.port.SearchPort

/**
 * [SearchPort] 的唯一生产实现（占位骨架，待 R3 接线）。
 *
 * 现状回源（grep 命中行，供接线对照，本类当前不直调这些件）：
 *  - 检索编排入口：
 *    `app/src/main/java/io/legado/app/model/webBook/SearchModel.kt:57`
 *    `fun search(searchId: Long, key: String) {`
 *  - 页码游标取值：
 *    `app/src/main/java/io/legado/app/model/webBook/SearchModel.kt:89`
 *    `val page = pageCursor.currentPage()`
 *  - 单路超时上限：
 *    `app/src/main/java/io/legado/app/model/webBook/SearchModel.kt:109`
 *    `withTimeout(30000L) {`
 *  - ViewModel 提交检索：
 *    `app/src/main/java/io/legado/app/ui/main/search/InkSearchViewModel.kt:228`
 *    `searchModel?.search(searchID, key)`
 *
 * TODO(R3 接线)：把 `query` 桥到上述既有检索编排；超时 / 中断路径按部分结果收口并置
 * `partial=true`。在核实可调用的既有 API 之前，本类不臆造模型 / 回调方法名。当前实现：
 * 返回显式失败态空页 + `partial=true`（占位视为未取到有效整页）。core 侧消费方只依赖
 * [SearchPort] 接口，grep 不到本实现类名（R4）。
 */
class SearchPortAdapter : SearchPort {

    override fun query(q: String, scope: String, page: Int): SearchPage {
        // TODO(R3)：接仓内既有检索编排；无已核实读取 API 前返回显式失败态空部分页。
        return SearchPage(items = emptyList(), page = page, partial = true)
    }
}
