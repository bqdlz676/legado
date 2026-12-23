package io.legado.app.core.host.bookdetail.model

/**
 * 书籍详情·书架与缓存标记快照（不可变，外部只读）。
 *
 * 为什么这样做：动作可用性与角标都依赖这四个布尔位，独立成件便于 action / model
 * 两侧同口径消费，不在状态机里散落零散标记。
 * 适用条件：纯 JVM；本件只存标记，判定规则在 action 子包收口。
 *
 * @property inShelf 是否已在书架。
 * @property hasUpdate 是否有未读的更新章节（待提醒口径）。
 * @property finished 是否已读完（阅读进度口径，区别于书籍本身连载完结状态）。
 * @property localCached 是否本地缓存（本地书无远端书源，不可换源）。
 */
data class BookFlags(
    val inShelf: Boolean,
    val hasUpdate: Boolean,
    val finished: Boolean,
    val localCached: Boolean,
)
