package io.legado.app.core.icon

/**
 * FEED-ICON-01 图标统一注册表（VectorDrawable 体系不变，不引新依赖）。
 *
 * 规格落点（§6.7 FEED-ICON-01）：图标字体 iconfont.ttf + iconfont_name.json 为参考方向；
 * 落文自有 VectorDrawable 体系不变。断言：新增图标走统一注册表；无散落 png。
 * kill switch：字体加载失败回 vector 资源。
 *
 * 基线差距：仓内无图标注册表件；`res/drawable` 既有 xml 矢量与少量位图（封面/错误图等保留件）。
 * 本件先把「新增图标登记入口 + 矢量名校验 + 位图拦截」收口为纯内核；既有自有 VectorDrawable
 * 保持不动，不迁移、不改名。
 *
 * 二阶影响：
 *  - 新增图标必须经注册表登记：散落 png 不进主链路；
 *  - 矢量名校验只认 `.xml` 名；位图资源仅允许保留件封面/错误图，不新增；
 *  - 字体加载失败：回退既有 vector 资源，不依赖 iconfont 运行时。
 */
data class IconEntry(
    /** 矢量资源名（不含扩展名，对应 drawable 目录下的 .xml 矢量）。 */
    val name: String,
    /** 图标语义描述（无障碍标签用）。 */
    val description: String,
)

/**
 * 图标注册表进程内实现：线程安全；同名重复登记以首次为准。
 */
class IconRegistry {

    private val lock = Any()
    private val entries = LinkedHashMap<String, IconEntry>()

    /** 登记一枚矢量图标；位图资源名拒绝入库。 */
    fun register(name: String, description: String): Boolean = synchronized(lock) {
        if (IconRegistry.isRaster(name)) return false
        if (entries.containsKey(name)) return false
        entries[name] = IconEntry(name, description)
        true
    }

    /** 取已登记条目；未登记回落通用回退矢量名。 */
    fun entryFor(name: String): IconEntry =
        entries[name] ?: IconEntry(FALLBACK_VECTOR, "通用图标")

    /** 已登记全表（只读）。 */
    fun all(): List<IconEntry> = synchronized(lock) { entries.values.toList() }

    /** 已登记数量。 */
    fun size(): Int = synchronized(lock) { entries.size }

    companion object {

        /** 回退矢量资源名（既有 drawable，字体加载失败回退到它）。 */
        const val FALLBACK_VECTOR = "ic_book_has"

        /**
         * 矢量名校验：注册表只收 `.xml` VectorDrawable 名；位图（png/jpg/webp）一律拦截。
         */
        fun isVectorName(name: String): Boolean = name.endsWith(".xml")

        /** 位图扩展名清单（散落 png 清点口径）；注册表不得收录这些。 */
        val RASTER_EXTENSIONS: Set<String> = setOf("png", "jpg", "jpeg", "webp", "gif")

        /** 判定名称是否位图资源。 */
        fun isRaster(name: String): Boolean {
            val ext = name.substringAfterLast('.', "").lowercase()
            return ext in RASTER_EXTENSIONS
        }
    }
}
