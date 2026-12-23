package io.legado.app.help.cloudread

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Y-03 阅读进度云同步 · 守卫单测（纯 JVM，不触网、不起 Application / Room）。
 *
 * 覆盖：
 * - 冲突裁决五例：本地新 / 远端新 / 相等 / 远端空 / 远端 JSON 损坏；
 * - 载荷 JSON 往返（四类字段齐全）；
 * - 编排计划：远端缺失全推、远端单类胜出拉取；
 * - 三处触发点源码存在性断言（防未来重构删断触发接线）。
 */
class CloudReadSyncGuardTest {

    // ── 冲突裁决：五例 ────────────────────────────────────────────────────

    @Test
    fun `local newer timestamp decides push local`() {
        assertEquals(LwwChoice.PUSH_LOCAL, decideLww(localTs = 200L, remoteTs = 100L))
    }

    @Test
    fun `remote newer timestamp decides pull remote`() {
        assertEquals(LwwChoice.PULL_REMOTE, decideLww(localTs = 100L, remoteTs = 200L))
    }

    @Test
    fun `equal timestamp keeps local without merge`() {
        assertEquals(LwwChoice.KEEP_LOCAL, decideLww(localTs = 200L, remoteTs = 200L))
    }

    @Test
    fun `remote empty timestamp decides push local`() {
        assertEquals(LwwChoice.PUSH_LOCAL, decideLww(localTs = 200L, remoteTs = 0L))
        assertEquals(LwwChoice.PUSH_LOCAL, decideLww(localTs = 0L, remoteTs = 0L))
    }

    @Test
    fun `corrupt remote payload decodes to null and falls back to remote absent`() {
        assertNull(CloudReadPayload.decode(""))
        assertNull(CloudReadPayload.decode(null))
        assertNull(CloudReadPayload.decode("{ this is not json "))
        // 损坏按远端空处理：编排层全部推本地，不抛异常。
        val local = SyncSnapshot(emptyMap())
        val plans = planSync(local, null)
        assertTrue(plans.all { it.choice == LwwChoice.PUSH_LOCAL })
    }

    // ── 载荷 JSON 往返 ────────────────────────────────────────────────────

    @Test
    fun `payload json round trip keeps all four categories`() {
        val payload = CloudReadPayload(
            modifiedAt = 1_700_000_000_000L,
            progress = listOf(
                ProgressEntry("左传", "佚名", chapterIndex = 3, chapterPos = 128, "隐公元年", 1_700_000_000_000L),
            ),
            notebook = listOf(
                NotebookEntry("克", "左传", "隐公元年", 1_700_000_000_001L),
            ),
            memos = listOf(
                MemoEntry("book-url-1", "批注正文", 1_700_000_000_002L),
            ),
            bookmarks = listOf(
                BookmarkEntry(time = 1_700_000_000_003L, bookName = "左传", bookAuthor = "佚名"),
            ),
            highlights = listOf(
                HighlightEntry(time = 1_700_000_000_004L, bookUrl = "book-url-1", bookName = "左传"),
            ),
            inkAnnotations = listOf(
                InkAnnotationEntry(id = "ink-1", bookUrl = "book-url-1", chapterTitle = "隐公元年", payloadRef = "ref", 1_700_000_000_005L),
            ),
        )

        val restored = CloudReadPayload.decode(CloudReadPayload.encode(payload))
        assertTrue("解码不应返回 null", restored != null)
        require(restored != null)
        assertEquals(payload.modifiedAt, restored.modifiedAt)
        assertEquals(1, restored.progress.size)
        assertEquals("隐公元年", restored.progress.first().chapterTitle)
        assertEquals(1, restored.notebook.size)
        assertEquals("克", restored.notebook.first().token)
        assertEquals(1, restored.memos.size)
        assertEquals("批注正文", restored.memos.first().content)
        assertEquals(1, restored.bookmarks.size)
        assertEquals("左传", restored.bookmarks.first().bookName)
        assertEquals(1, restored.highlights.size)
        assertEquals("book-url-1", restored.highlights.first().bookUrl)
        assertEquals(1, restored.inkAnnotations.size)
        assertEquals("ink-1", restored.inkAnnotations.first().id)
    }

    // ── 编排计划 ───────────────────────────────────────────────────────────

    @Test
    fun `plan pushes every category when remote absent`() {
        val local = SyncSnapshot(
            mapOf(
                CloudReadCategory.PROGRESS to 100L,
                CloudReadCategory.NOTEBOOK to 100L,
                CloudReadCategory.MEMOS to 100L,
                CloudReadCategory.BOOKMARKS to 100L,
                CloudReadCategory.HIGHLIGHTS to 100L,
                CloudReadCategory.INK_ANNOTATIONS to 100L,
            ),
        )
        val plans = planSync(local, null)
        assertEquals(CloudReadCategory.ALL.size, plans.size)
        assertTrue(plans.all { it.choice == LwwChoice.PUSH_LOCAL })
    }

    @Test
    fun `plan pulls remote newer category and keeps local elsewhere`() {
        val local = SyncSnapshot(
            mapOf(
                CloudReadCategory.PROGRESS to 100L,
                CloudReadCategory.NOTEBOOK to 200L,
                CloudReadCategory.MEMOS to 200L,
                CloudReadCategory.BOOKMARKS to 200L,
                CloudReadCategory.HIGHLIGHTS to 200L,
                CloudReadCategory.INK_ANNOTATIONS to 0L,
            ),
        )
        val remote = CloudReadPayload(
            progress = listOf(ProgressEntry(modifiedAt = 300L)),
            notebook = listOf(NotebookEntry(modifiedAt = 100L)),
            memos = listOf(MemoEntry(modifiedAt = 200L)),
            bookmarks = listOf(BookmarkEntry(time = 200L)),
            highlights = listOf(HighlightEntry(time = 200L)),
            inkAnnotations = emptyList(),
        )
        val plans = planSync(local, remote).associateBy { it.category }
        assertEquals(LwwChoice.PULL_REMOTE, plans[CloudReadCategory.PROGRESS]!!.choice)
        assertEquals(LwwChoice.PUSH_LOCAL, plans[CloudReadCategory.NOTEBOOK]!!.choice)
        assertEquals(LwwChoice.KEEP_LOCAL, plans[CloudReadCategory.MEMOS]!!.choice)
        assertEquals(LwwChoice.KEEP_LOCAL, plans[CloudReadCategory.BOOKMARKS]!!.choice)
        assertEquals(LwwChoice.KEEP_LOCAL, plans[CloudReadCategory.HIGHLIGHTS]!!.choice)
        assertEquals(LwwChoice.PUSH_LOCAL, plans[CloudReadCategory.INK_ANNOTATIONS]!!.choice)
    }

    // ── 三处触发点源码断言 ──────────────────────────────────────────────────

    @Test
    fun `trigger symbols exist in whitelisted sources`() {
        val sourceRoot = sourceRoot()
        val missing = triggerWhitelist.filterNot { (relativePath, _) ->
            File(sourceRoot, relativePath).isFile
        }.map { it.first }
        assertTrue("触发点源文件缺失：$missing", missing.isEmpty())

        val absent = triggerWhitelist.mapNotNull { (relativePath, symbol) ->
            val source = File(sourceRoot, relativePath).readText()
            if (source.contains(symbol)) null else relativePath to symbol
        }
        assertTrue("触发符号未落地：$absent", absent.isEmpty())
    }

    // ── 手动入口与成功状态点源码断言 ──────────────────────────────────────

    @Test
    fun `manual sync row dispatches trigger in settings groups`() {
        val sourceRoot = sourceRoot()
        val absent = manualEntryWhitelist.mapNotNull { (relativePath, symbol) ->
            val file = File(sourceRoot, relativePath)
            if (!file.isFile || !file.readText().contains(symbol)) relativePath to symbol else null
        }
        assertTrue("手动同步入口接线未落地：$absent", absent.isEmpty())
    }

    @Test
    fun `success status dot flows from sync state to row card`() {
        val sourceRoot = sourceRoot()
        val absent = statusDotWhitelist.mapNotNull { (relativePath, symbol) ->
            val file = File(sourceRoot, relativePath)
            if (!file.isFile || !file.readText().contains(symbol)) relativePath to symbol else null
        }
        assertTrue("成功状态点渲染链路未落地：$absent", absent.isEmpty())
    }

    private fun sourceRoot(): File = sequenceOf(File("src/main/java"), File("app/src/main/java"))
        .first { it.isDirectory }

    private companion object {
        /** 触发点白名单：文件相对 sourceRoot + 必须出现的调用符号（防未来重构删断）。 */
        val triggerWhitelist = listOf(
            "io/legado/app/model/ReadBook.kt" to "CloudReadSync.trigger(SyncReason.CHAPTER_END)",
            "io/legado/app/help/LifecycleHelp.kt" to "onEnterBackground",
            "io/legado/app/App.kt" to "CloudReadSync.trigger(SyncReason.BACKGROUND)",
            "io/legado/app/ui/config/b3/B3SettingActions.kt" to "CloudReadSync.trigger(SyncReason.MANUAL)",
            "io/legado/app/ui/config/b3/B3SettingHost.kt" to "B3SettingAction.SyncNow",
        )

        /** 手动同步行白名单：行标题与动作分派落在设置分组装配层。 */
        val manualEntryWhitelist = listOf(
            "io/legado/app/ui/config/b3/B3SettingGroups.kt" to "立即同步",
            "io/legado/app/ui/config/b3/B3SettingGroups.kt" to "B3SettingAction.SyncNow",
        )

        /** 成功状态点白名单：状态流 → 宿主 → 纯状态 → 行模型 → 行卡渲染逐段留引用。 */
        val statusDotWhitelist = listOf(
            "io/legado/app/help/cloudread/CloudReadSync.kt" to "val status: StateFlow<CloudReadSyncStatus>",
            "io/legado/app/ui/config/b3/B3SettingHost.kt" to "CloudReadSync.status.collectAsState",
            "io/legado/app/ui/config/b3/B3SettingUiState.kt" to "cloudSyncSuccess",
            "io/legado/app/ui/config/b3/B3SettingGroups.kt" to "statusDot = state.cloudSyncSuccess",
            "io/legado/app/ui/config/b3/B3SettingScreen.kt" to "statusDot = row.statusDot",
            "io/legado/app/ui/card/SettingRowCard.kt" to "statusDot",
            "io/legado/app/ui/card/CardTokens.kt" to "statusDotSize",
        )
    }
}
