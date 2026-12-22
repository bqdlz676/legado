package io.legado.app.ui.book.read.ink

import io.legado.app.ui.config.b3.A11yPreferenceBridge

/**
 * 阅读页顶栏图标型控件的读屏描述目录（纯 JVM，不触 Compose / Context）。
 *
 * 覆盖槽位：返回、书讯、更多、批注角标。描述经 [A11yPreferenceBridge.labelFor] 走无障碍
 * 注册表口径；未登记回落本目录可见文案，保证 TalkBack 不缺文本替代。
 *
 * 边界：本件只出描述文本；顶栏调用点接线随 [InkReaderChrome] 大文件拆分后落位，
 * 不在大文件内直接改描述。
 */
object InkChromeTopBarDescriptions {

    /** 返回：注册表键 `back`。 */
    const val FALLBACK_BACK = "返回"

    /** 书讯：注册表未单列，回落书籍信息口径。 */
    const val FALLBACK_BOOK_INFO = "书籍信息"

    /** 更多：顶栏菜单。 */
    const val FALLBACK_MORE = "更多"

    /** 批注角标：注册表键 `reader.highlight`。 */
    const val FALLBACK_ANNOTATION = "注释"

    fun back(): String = A11yPreferenceBridge.labelFor("back", FALLBACK_BACK)

    fun bookInfo(): String = A11yPreferenceBridge.labelFor("reader.book_info", FALLBACK_BOOK_INFO)

    fun more(): String = A11yPreferenceBridge.labelFor("reader.menu", FALLBACK_MORE)

    fun annotation(): String = A11yPreferenceBridge.labelFor("reader.highlight", FALLBACK_ANNOTATION)
}
