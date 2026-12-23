package io.legado.app.ui.book.read

import io.legado.app.ui.components.InkIconSet

/**
 * 选区弹窗动作 → 矢量图标映射（切片-24 `POPUP_ACTIONS` 落点）。
 *
 * 为什么映射单独收成纯 JVM 对象：[TextActionMenu] 的条目分区由既有配置口径裁决，
 * 图标对应关系由普通 JVM 单测钉在本对象上，不依赖 Android runtime、不测像素。
 *
 * 语义对应（切片-24 弹窗四件：复制 / 高亮 / 搜索 / 分享）：
 *  - [TextSelectMenuItem.Copy] 复制 → [InkIconSet.POPUP_COPY]；
 *  - [TextSelectMenuItem.Highlight] 划线 → [InkIconSet.POPUP_HIGHLIGHT]；
 *  - [TextSelectMenuItem.Search] 搜本书内容 → [InkIconSet.POPUP_SEARCH]；
 *  - [TextSelectMenuItem.Share] 分享 → [InkIconSet.POPUP_SHARE]。
 *
 * 回落：词典 / 浏览器 / 朗读 / 替换 / 书签 / 外部 PROCESS_TEXT 等条目在 62 枚登记表内无对应图标，
 * 回落纯文字，不拿放大镜顶替词典、不拿分享顶替外链。
 */
object PopupActionIcons {

    /** 条目 → 图标；无对应图标的条目返回 null，界面侧只画文字。 */
    fun iconFor(item: TextSelectMenuItem): Int? = when (item) {
        TextSelectMenuItem.Copy -> InkIconSet.POPUP_COPY
        TextSelectMenuItem.Highlight -> InkIconSet.POPUP_HIGHLIGHT
        TextSelectMenuItem.Search -> InkIconSet.POPUP_SEARCH
        TextSelectMenuItem.Share -> InkIconSet.POPUP_SHARE
        else -> null
    }

    /** 条目按枚举顺序陈列的图标清单，供单测断言四枚齐全、不重复。 */
    val ordered: List<Int?> = TextSelectMenuItem.entries.map { iconFor(it) }
}
