package io.legado.app.ui.card

import io.legado.app.ui.components.InkIconSet

/**
 * 空态/无结果 → 矢量图标映射（切片-24 `STATE_EMPTY` / `STATE_NOTFOUND` 落点）。
 *
 * 语义对应：
 *  - [EmptyKind.NotFound] 搜索/筛选无结果 → [InkIconSet.STATE_NOTFOUND]（淡金点 + 「无」字描边）；
 *  - [EmptyKind.EmptyShelf] 空书架：卡面主视觉仍是切片-25 规格的 96dp 书脊线稿，
 *    [InkIconSet.STATE_EMPTY]（金点 + 「空」字）暂无独立槽位，返回 null，不挤掉书脊构图；
 *  - [EmptyKind.Offline] 离线：朱砂断环为既有自绘主视觉，无对应登记图标，返回 null。
 *
 * 回落口径与弹窗/画板同：无对应图标的变体返回 null，界面只保留既有自绘视觉，不拿图标顶替。
 */
object StateIcons {

    /** 空态变体 → 图标；无槽位的变体返回 null。 */
    fun iconFor(kind: EmptyKind): Int? = when (kind) {
        EmptyKind.NotFound -> InkIconSet.STATE_NOTFOUND
        EmptyKind.EmptyShelf -> null
        EmptyKind.Offline -> null
    }
}
