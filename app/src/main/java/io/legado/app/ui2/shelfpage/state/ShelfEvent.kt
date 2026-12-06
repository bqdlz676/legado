package io.legado.app.ui2.shelfpage.state

import io.legado.app.ui2.skin.model.SkinId

/**
 * 书架页上行事件：视图只发事件，不直接改状态；状态归接线层 / ViewModel 归约。
 */
sealed interface ShelfEvent {

    /** 点开书脊，进入阅读页。 */
    data class Open(val id: String) : ShelfEvent

    /** 长按书脊，进入选中 / 多选态。 */
    data class LongPress(val id: String) : ShelfEvent

    /** 顶栏导入：拉取书源目录或导入本地书籍。 */
    data object Import : ShelfEvent

    /** 错误态重试：重新拉取书架；断网时由接线层先走一次连通性检查。 */
    data object Retry : ShelfEvent

    /** 切换皮肤：目标 id 经注册表查找，未命中回落默认皮肤。 */
    data class SwitchSkin(val target: SkinId) : ShelfEvent
}
