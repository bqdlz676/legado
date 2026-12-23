package io.legado.app.port

import io.legado.app.core.port.AppearanceEntry2
import io.legado.app.core.port.AppearanceStore2Port

/**
 * [AppearanceStore2Port] 的唯一生产实现（app 接线层；本类是该端口唯一实现类，R4）。
 *
 * 职责边界：只做「按书保存 / 回填出场表」的出口收敛，不在本类内复制同书同章覆盖、行式编解码、
 * 坏行容错等既有规则（R3）。被调既有件锚点（开写前 grep 命中的真实件，禁止编造方法名）：
 *  - `app/src/main/java/io/legado/app/help/person/AppearanceTable.kt:219`
 *    `fun persistAppearances(file: File)` —— 压实全量写主表。
 *  - `app/src/main/java/io/legado/app/help/person/AppearanceTable.kt:225`
 *    `fun restoreAppearances(file: File)` —— 回填出场表。
 *  - `app/src/main/java/io/legado/app/help/person/AppearanceTable.kt:324`
 *    `fun recordAppearance(record: AppearanceRecord)` —— 单条登记。
 *  - `app/src/main/java/io/legado/app/ui/book/read/ink/AppearanceStore.kt:31` / `:36`
 *    `restore(context)` / `persist(context)` —— 阅读链路既有薄接线（R5 对照组）。
 *
 * TODO(R3 接线)：持久化 / 回填 lambda 最终桥到上述既有出场表；在核实可调用的既有 API 之前，
 * 本类不臆造仓库 / DAO 方法名。任何 IO 异常在实现内收敛为失败态：`save` 静默收束不外抛，
 * `load` 失败返回显式失败态 `null`。core 侧消费方只依赖 [AppearanceStore2Port] 接口，
 * grep 不到本实现类名（R4）。
 */
class AppearanceStore2Adapter(
    private val persist: (String, Map<String, List<AppearanceEntry2>>) -> Unit,
    private val restore: (String) -> Map<String, List<AppearanceEntry2>>?,
) : AppearanceStore2Port {

    override fun save(bookId: String, map: Map<String, List<AppearanceEntry2>>) {
        if (bookId.isBlank()) return
        runCatching { persist(bookId, map) }
    }

    override fun load(bookId: String): Map<String, List<AppearanceEntry2>>? {
        if (bookId.isBlank()) return null
        return runCatching { restore(bookId) }.getOrNull()
    }
}
