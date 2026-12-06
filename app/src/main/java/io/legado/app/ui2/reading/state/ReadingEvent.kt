package io.legado.app.ui2.reading.state

import io.legado.app.ui2.skin.model.SkinId

/**
 * 阅读页交互事件：中央点按切换工具栏 / 翻页 / 开目录 / 换肤。
 * 事件只携带决策所需的最小数据，渲染层不回读界面状态。
 */
sealed interface ReadingEvent {

    /** 点按屏幕中央：切换顶部 / 底部工具栏显隐。 */
    object TapCenter : ReadingEvent

    /** 下一页。 */
    object NextPage : ReadingEvent

    /** 上一页。 */
    object PrevPage : ReadingEvent

    /** 打开目录并定位到第 [chapterIndex] 章（0 基）。 */
    data class OpenCatalog(val chapterIndex: Int) : ReadingEvent

    /** 选定皮肤 [skinId]；皮肤 id 稳定，不携带整套样式。 */
    data class PickSkin(val skinId: SkinId) : ReadingEvent
}
