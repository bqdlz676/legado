package io.legado.app.core.syncquota.quota

/**
 * 云端可计量对象类型：云同步侧只对这几类条目单独计数，类型之间配额互不占用。
 * 为什么枚举封闭：配额台账按类型分组，类型可穷举便于单测逐类断言；新增类型需显式扩枚举。
 */
enum class QuotaKind {
    /** 书签条目：按条计量。 */
    Bookmark,

    /** 阅读进度记录：按条计量。 */
    Progress,

    /** 笔记摘录：按条计量。 */
    Note,

    /** 书架同步条目：按条计量。 */
    Shelf,
    ;

    /** 类型对外短名；纯函数派生，不依赖资源串，便于快照落盘与对账。 */
    val label: String get() = name.lowercase()
}
