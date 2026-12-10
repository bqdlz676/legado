package io.legado.app.port

import io.legado.app.core.port.InkStore
import io.legado.app.core.port.InkStroke

/**
 * [InkStore] 的唯一生产实现（占位骨架，待 R3 接线）。
 *
 * 现状回源（grep 命中行，供接线对照，本类当前不直调这些件）：
 *  - 画板笔迹模型：
 *    `app/src/main/java/io/legado/app/ui/components/inkslate/InkSlateModel.kt:90`
 *    `data class Stroke(`
 *  - 阅读页笔迹视图：
 *    `app/src/main/java/io/legado/app/ui/book/read/page/InkView.kt:48`
 *    `class Stroke(val color: Int, var baseWidth: Float) {`
 *
 * TODO(R3 接线)：把 `save` / `load` 桥到仓内既有笔迹持久化件；在核实可调用的既有 API
 * 之前，本类不臆造仓库 / DAO 方法名。当前实现：`save` 静默收束、不外抛；`load` 返回
 * 显式失败态空列表，[alertCode] 为 `null`。core 侧消费方只依赖 [InkStore] 接口，
 * grep 不到本实现类名（R4）。
 */
class InkStoreAdapter : InkStore {

    override fun save(pageId: String, strokes: List<InkStroke>) {
        // TODO(R3)：接仓内既有笔迹持久化；无已核实写入 API 前不落盘，失败不外抛。
    }

    override fun load(pageId: String): List<InkStroke> {
        // TODO(R3)：接仓内既有笔迹读取；无已核实读取 API 前返回显式失败态空列表。
        return emptyList()
    }

    override fun alertCode(): String? = null
}
