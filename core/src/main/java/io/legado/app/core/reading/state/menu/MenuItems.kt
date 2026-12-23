package io.legado.app.core.reading.state.menu

import io.legado.app.core.reading.state.machine.ReadPhase

/**
 * 选区菜单项：顺序即枚举声明序，固定可复现。
 */
enum class MenuItem {
    /** 复制选中文本。 */
    COPY,

    /** 翻译选区。 */
    TRANSLATE,

    /** 分享选区。 */
    SHARE,

    /** 加入书签。 */
    BOOKMARK,

    /** 记批注 / 笔记。 */
    NOTE,

    /** 站内 / 全网搜索选区。 */
    SEARCH,

    /** 朗读选区。 */
    SPEAK
}

/**
 * 可用项集合：按当前态与选区有无给出；返回列表顺序固定为 [MenuItem] 声明序。
 *
 * 〔规则〕
 * - Selection / Menu 态且选区非空：全量七项。
 * - Translating 态：翻译进行中，TRANSLATE 项不出，其余六项随非空选区给出。
 * - 其余态（Loading / Scrolling / Exiting），或无选区 / 空选区：返回空表。
 */
object MenuItems {

    fun forPhase(
        phase: ReadPhase,
        hasSelection: Boolean,
        selectionEmpty: Boolean,
    ): List<MenuItem> {
        if (!hasSelection || selectionEmpty) return emptyList()
        return when (phase) {
            ReadPhase.Selection, ReadPhase.Menu -> MenuItem.entries.toList()
            ReadPhase.Translating ->
                MenuItem.entries.filter { it != MenuItem.TRANSLATE }
            ReadPhase.Loading,
            ReadPhase.Scrolling,
            ReadPhase.Exiting -> emptyList()
        }
    }
}
