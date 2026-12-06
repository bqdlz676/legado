package io.legado.app.core.reading.page.jump

import io.legado.app.core.reading.page.pos.ReadAnchor

/**
 * 跳转目标四型：章首 / 章末 / 百分比 / 书签锚。
 *
 * - [ChapterStart]：跳到指定章首页。
 * - [ChapterEnd]：跳到指定章末页。
 * - [ByPercent]：按全书百分比 `0..100` 落章落页；越界由解析器夹取。
 * - [Bookmark]：回到已存书签锚点；锚点非法时由解析器回落书首。
 *
 * 密封类收敛跳转入口类型，避免上层散字符串判断；解析口径归 [JumpResolver]。
 */
sealed class JumpTarget {

    data class ChapterStart(val chapterIndex: Int) : JumpTarget()

    data class ChapterEnd(val chapterIndex: Int) : JumpTarget()

    data class ByPercent(val percent: Int) : JumpTarget()

    data class Bookmark(val anchor: ReadAnchor) : JumpTarget()
}
