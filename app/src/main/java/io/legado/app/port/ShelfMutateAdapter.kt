package io.legado.app.port

import io.legado.app.core.port.DeleteState
import io.legado.app.core.port.DeletionTicket
import io.legado.app.core.port.ShelfMutatePolicy
import io.legado.app.core.port.ShelfMutatePort

/**
 * [ShelfMutatePort] 的唯一生产实现（占位骨架，待 R3 接线）。
 *
 * 现状回源（grep 命中行，供接线对照，本类当前不直调这些件）：
 *  - 书架单条删除：
 *    `app/src/main/java/io/legado/app/ui/main/bookshelf/InkShelfFragment.kt:314`
 *    `appDb.bookDao.delete(book)`
 *  - 管理页批量删除：
 *    `app/src/main/java/io/legado/app/ui/book/manage/BookshelfManageViewModel.kt:100`
 *    `appDb.bookDao.delete(*books.toTypedArray())`
 *  - 本地文件连带删除：
 *    `app/src/main/java/io/legado/app/ui/book/manage/BookshelfManageViewModel.kt:103`
 *    `LocalBook.deleteBook(it, deleteOriginal)`
 *
 * TODO(R3 接线)：把 `softDelete` / `undoDelete` / `commitDelete` 桥到上述既有持久化件；
 * 在核实可调用的既有 API 之前，本类不臆造 DAO / 仓库方法名。当前实现：软删返回空票号
 * 占位票据；撤销返回显式失败态 `false`；提交静默收束、不外抛；状态读取返回兜底
 * [DeleteState.ACTIVE]。core 侧消费方只依赖 [ShelfMutatePort] 接口，grep 不到本实现类名（R4）。
 */
class ShelfMutateAdapter : ShelfMutatePort {

    override fun softDelete(bookId: String): DeletionTicket {
        // TODO(R3)：接仓内既有书架软删登记；无已核实写入 API 前发空票号占位，不落库。
        return DeletionTicket(
            ticketId = "",
            bookId = bookId,
            deletedAtMs = 0L,
            undoDeadlineMs = ShelfMutatePolicy.UNDO_WINDOW_MS,
        )
    }

    override fun undoDelete(ticketId: String): Boolean {
        // TODO(R3)：接仓内既有撤销恢复；无已核实读取 API 前返回显式失败态 false。
        return false
    }

    override fun commitDelete(bookId: String) {
        // TODO(R3)：接仓内既有物理删；无已核实删除 API 前不落盘，失败不外抛。
    }

    override fun stateOf(bookId: String): DeleteState {
        // TODO(R3)：接仓内既有状态读取；无已核实读取 API 前返回兜底 ACTIVE。
        return DeleteState.ACTIVE
    }
}
