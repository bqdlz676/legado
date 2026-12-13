package io.legado.app.ui.rss.subscribe

/**
 * 落文 · RSS 订阅屏空态档位（纯数据，无 Android / Compose 依赖，可 JVM 直接断言）。
 *
 * 优先级高 → 低：错误 > 离线 > 检索无果 > 空库；列表非空归内容态。
 * 〔为什么错误压离线〕源流没读到时谈离线 / 空库都是误导；离线只在无错误但断网时兜底缓存提示。
 */
enum class RssSubscribeEmptySlot {
    /** 拉取 / 解析失败：错误态可重试。 */
    ERROR,

    /** 网络不可用：走 InkEmptyState 既有 offline 档兜底。 */
    OFFLINE,

    /** 有检索词但无命中：无果文案。 */
    QUERY_EMPTY,

    /** 空订阅库：引导去管理页添加。 */
    ALL_EMPTY,

    /** 列表非空：渲染条目。 */
    CONTENT,
}

/**
 * RSS 订阅空态档位纯推导入口。
 *
 * 只入参既有判定字段，不碰网络 / 宿主状态；Compose 层把 errorMessage / offline / query /
 * 列表是否为空灌进来，单测逐档断言优先级（离线不覆盖错误态等）。
 */
object RssSubscribeEmptySlotDeriver {

    fun derive(
        errorMessage: String?,
        offline: Boolean,
        query: String,
        listEmpty: Boolean,
    ): RssSubscribeEmptySlot = when {
        !listEmpty -> RssSubscribeEmptySlot.CONTENT
        errorMessage != null -> RssSubscribeEmptySlot.ERROR
        offline -> RssSubscribeEmptySlot.OFFLINE
        query.isNotBlank() -> RssSubscribeEmptySlot.QUERY_EMPTY
        else -> RssSubscribeEmptySlot.ALL_EMPTY
    }
}
