package io.legado.app.port

import io.legado.app.core.port.ProgressStore
import io.legado.app.core.port.SavedProgress

/**
 * [ProgressStore] 的唯一生产实现（占位骨架，待 R3 接线）。
 *
 * 现状回源（grep 命中行，供接线对照，本类当前不直调这些件）：
 *  - 进度保存调用点：
 *    `app/src/main/java/io/legado/app/ui/book/read/ReadBookViewModel.kt:136`
 *    `ReadBook.saveCurrentBookProgress() //启用恢复进度提示`
 *  - 进度记录形态：
 *    `app/src/main/java/io/legado/app/data/entities/BookProgress.kt:3`
 *    `data class BookProgress(`
 *  - 内存进度字段：
 *    `app/src/main/java/io/legado/app/model/ReadBook.kt:181`
 *    `var durChapterPos = 0`
 *
 * TODO(R3 接线)：把 `save` / `load` 桥到上述既有持久化件；在核实可调用的既有 API 之前，
 * 本类不臆造 DAO / 仓库方法名。当前实现：`save` 静默收束、不外抛；`load` 返回显式失败
 * 态 `null`。core 侧消费方只依赖 [ProgressStore] 接口，grep 不到本实现类名（R4）。
 */
class ProgressStoreAdapter : ProgressStore {

    override fun save(bookId: String, offset: Long, chapterIndex: Int) {
        // TODO(R3)：接仓内既有进度持久化；无已核实写入 API 前不落盘，失败不外抛。
    }

    override fun load(bookId: String): SavedProgress? {
        // TODO(R3)：接仓内既有进度读取；无已核实读取 API 前返回显式失败态 null。
        return null
    }
}
