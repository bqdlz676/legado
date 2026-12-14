package io.legado.app.ui.book.source.manage

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 多选可达性契约测试（书源管理屏 + 词典规则屏同构缺口）。
 *
 * 背景：旧实现空选状态下没有任何手势能进入多选——行点击只在已进入选择模式后才 toggle，
 * 长按落在单条操作 Sheet，首条勾选不可达。本测试把两条回源接缝钉死在源码层：
 *  1. 长按行 → 走 toggleSelect，空选即勾选首条并进入多选；
 *  2. 原长按承接的单条操作能力不丢：书源屏挪到行尾更多按钮，词典屏保留行内单条动作。
 *
 * 断言字面量逐字抄自生产源，不自造文案；纯文本回源，不构造 ViewModel / Compose 帧。
 */
class SourceManageSelectionEntryContractTest {

    private val sourceRow by lazy { readSource("src/main/java/io/legado/app/ui/book/source/manage/SourceManageRow.kt") }
    private val sourceScreen by lazy { readSource("src/main/java/io/legado/app/ui/book/source/manage/SourceManageScreen.kt") }
    private val dictScreen by lazy { readSource("src/main/java/io/legado/app/ui/dict/rule/DictRuleScreen.kt") }

    // ─────────────────────────── 书源管理屏 ───────────────────────────

    @Test
    fun `书源行长按进入多选并勾选当前行`() {
        assertTrue(sourceRow.contains("onLongClick = onToggleSelect,"))
        // 选择模式内点按仍走 toggle；非选择模式点按进编辑，原语义不变。
        assertTrue(sourceRow.contains("onClick = { if (inSelectionMode) onToggleSelect() else onOpenEdit() },"))
        // 长按不再回落到单条操作 Sheet，避免多选入口被单条动作占用。
        assertFalse(sourceRow.contains("onLongClick = onMore"))
    }

    @Test
    fun `书源行尾更多按钮承接单条操作 Sheet`() {
        assertTrue(sourceRow.contains("MoreButton(onClick = onMore)"))
        assertTrue(sourceRow.contains("InkIconButton("))
        // 触达区引用最小触控档常量，不内联字面量尺寸。
        assertTrue(sourceRow.contains("modifier = Modifier.size(ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp),"))
        // 行尾按钮仍接到 ItemActions 单条 Sheet，单条能力不丢。
        assertTrue(
            sourceScreen.contains(
                "onMore = { callbacks.onOpenSheet(ManageSheet.ItemActions(source.bookSourceUrl)) },"
            )
        )
    }

    // ─────────────────────────── 词典规则屏（同构） ───────────────────────────

    @Test
    fun `词典规则行长按进入多选并勾选当前行`() {
        assertTrue(dictScreen.contains("onLongClick = { onToggleSelect(rule.name) },"))
        assertTrue(
            dictScreen.contains(
                "onClick = { if (state.selectionMode) onToggleSelect(rule.name) else onEdit(rule) },"
            )
        )
    }

    @Test
    fun `词典规则单条动作仍由行内 MiniAction 承接`() {
        assertTrue(dictScreen.contains("MiniAction(\"上移\", { onMove(rule, false) })"))
        assertTrue(dictScreen.contains("MiniAction(\"下移\", { onMove(rule, true) })"))
        assertTrue(dictScreen.contains("MiniAction(\"编辑\", { onEdit(rule) })"))
        assertTrue(dictScreen.contains("MiniAction(\"删除\", { onRequestDelete(rule) }, danger = true)"))
    }

    private fun readSource(pathInApp: String): String {
        val file = listOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull { it.isFile }
            ?: error("Missing project file: $pathInApp")
        return file.readText()
            .lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
            .replace("\r\n", "\n")
    }
}
