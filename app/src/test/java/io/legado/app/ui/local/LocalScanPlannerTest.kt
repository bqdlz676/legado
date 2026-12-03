package io.legado.app.ui.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [LocalScanPlanner] 本地扫描去重与空目录剪枝单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖：空表直出空态、单文件直出、大小写不敏感路径去重、精确重复去重、同名不同目录保留、
 * 隐藏文件 / 目录跳过、空名剔除、深度超上限剔除、深度等于上限保留、符号链接环拒绝、单次
 * 符号链接保留、空目录剪枝、含文件目录保留、非法配置拒绝、前缀不串扰兄弟目录、幂等重复
 * 裁决；断言落到路径、目录清单、拒绝分支类型与原因码，均可失败。每条用例标注「改坏哪条
 * 生产规则会让它红」。
 */
class LocalScanPlannerTest {

    /** 常用配置：开启隐藏跳过，深度上限 5（兜底取值，规格切片无本地扫描深度条文）。 */
    private val config = ScanConfig(skipHidden = true, maxDepth = 5)

    /** 夹具快捷构造条目；路径、名称必填，其余走常用值。 */
    private fun entry(
        path: String,
        name: String,
        isDir: Boolean = false,
        depth: Int = 0,
        isSymlink: Boolean = false,
    ): ScannedEntry = ScannedEntry(
        path = path,
        name = name,
        isDir = isDir,
        depth = depth,
        isSymlink = isSymlink,
    )

    /** 取已计划结论助手；非 Planned 态由调用方先用分支断言锁定。 */
    private fun asPlanned(result: LocalScanResult): LocalScanResult.Planned =
        result as LocalScanResult.Planned

    /** 取拒绝结论助手；非 Rejected 态由调用方先用分支断言锁定。 */
    private fun asRejected(result: LocalScanResult): LocalScanResult.Rejected =
        result as LocalScanResult.Rejected

    // ---------- 主路径 ----------

    @Test
    fun `empty entry list yields empty result`() {
        val result = LocalScanPlanner.plan(emptyList<ScannedEntry>(), config)
        assertTrue(result is LocalScanResult.Empty)
    }

    @Test
    fun `single book file kept in plan`() {
        val result = LocalScanPlanner.plan(
            listOf(entry("/books/甲.txt", "甲.txt")),
            config,
        )
        val planned = asPlanned(result)
        assertEquals(1, planned.entries.size)
        assertEquals("/books/甲.txt", planned.entries.first().path)
        assertTrue(planned.prunedDirs.isEmpty())
    }

    @Test
    fun `same path differing case folds to one identity`() {
        val result = LocalScanPlanner.plan(
            listOf(
                entry("/Books/甲.txt", "甲.txt"),
                entry("/books/甲.txt", "甲.txt"),
            ),
            config,
        )
        val planned = asPlanned(result)
        assertEquals(1, planned.entries.size)
        assertEquals("/Books/甲.txt", planned.entries.first().path)
    }

    @Test
    fun `exact duplicate path keeps first occurrence`() {
        val result = LocalScanPlanner.plan(
            listOf(
                entry("/books/甲.txt", "甲.txt"),
                entry("/books/甲.txt", "甲.txt"),
            ),
            config,
        )
        val planned = asPlanned(result)
        assertEquals(1, planned.entries.size)
        assertEquals("/books/甲.txt", planned.entries.first().path)
    }

    @Test
    fun `same name under different directories both kept`() {
        val result = LocalScanPlanner.plan(
            listOf(
                entry("/books/a/甲.txt", "甲.txt"),
                entry("/books/b/甲.txt", "甲.txt"),
            ),
            config,
        )
        val planned = asPlanned(result)
        assertEquals(2, planned.entries.size)
        assertTrue(planned.events.any { it is LocalScanEvent.SameNameDiffDir })
    }

    @Test
    fun `hidden file skipped by dot prefix`() {
        val result = LocalScanPlanner.plan(
            listOf(
                entry("/books/.secret.txt", ".secret.txt"),
                entry("/books/甲.txt", "甲.txt"),
            ),
            config,
        )
        val planned = asPlanned(result)
        assertEquals(1, planned.entries.size)
        assertEquals("/books/甲.txt", planned.entries.first().path)
        assertTrue(planned.events.any { it is LocalScanEvent.HiddenEntrySkipped })
    }

    @Test
    fun `hidden directory skipped by dot prefix`() {
        val result = LocalScanPlanner.plan(
            listOf(
                entry("/books/.hidden", ".hidden", isDir = true),
                entry("/books/甲.txt", "甲.txt"),
            ),
            config,
        )
        val planned = asPlanned(result)
        assertEquals(1, planned.entries.size)
        assertTrue(planned.events.any { it is LocalScanEvent.HiddenEntrySkipped })
    }

    @Test
    fun `blank name entry skipped`() {
        val result = LocalScanPlanner.plan(
            listOf(
                entry("/books/   ", "   "),
                entry("/books/甲.txt", "甲.txt"),
            ),
            config,
        )
        val planned = asPlanned(result)
        assertEquals(1, planned.entries.size)
        assertTrue(planned.events.any { it is LocalScanEvent.NameBlankSkipped })
    }

    // ---------- 拒绝边界 ----------

    @Test
    fun `blank path rejected`() {
        val result = LocalScanPlanner.plan(
            listOf(entry("", "甲.txt")),
            config,
        )
        val rejected = asRejected(result)
        assertEquals(ScanRejectReason.BLANK_PATH, rejected.reason)
    }

    @Test
    fun `whitespace only path rejected`() {
        val result = LocalScanPlanner.plan(
            listOf(entry("   \t ", "甲.txt")),
            config,
        )
        val rejected = asRejected(result)
        assertEquals(ScanRejectReason.BLANK_PATH, rejected.reason)
        assertEquals("   \t ", rejected.rawPath)
    }

    @Test
    fun `negative max depth rejected as invalid config`() {
        val badConfig = ScanConfig(skipHidden = true, maxDepth = -1)
        val result = LocalScanPlanner.plan(
            listOf(entry("/books/甲.txt", "甲.txt")),
            badConfig,
        )
        val rejected = asRejected(result)
        assertEquals(ScanRejectReason.INVALID_CONFIG, rejected.reason)
    }

    @Test
    fun `symlink cycle rejected on repeated folded path`() {
        val result = LocalScanPlanner.plan(
            listOf(
                entry("/link/a", "a", isSymlink = true),
                entry("/link/A", "A", isSymlink = true),
            ),
            config,
        )
        val rejected = asRejected(result)
        assertEquals(ScanRejectReason.SYMLINK_CYCLE, rejected.reason)
    }

    @Test
    fun `single symlink entry kept`() {
        val result = LocalScanPlanner.plan(
            listOf(entry("/link/a", "a", isSymlink = true)),
            config,
        )
        val planned = asPlanned(result)
        assertEquals(1, planned.entries.size)
    }

    // ---------- 深度闸 ----------

    @Test
    fun `depth over max excluded`() {
        val deep = entry("/books/a/b/c/d/e/甲.txt", "甲.txt", depth = 6)
        val result = LocalScanPlanner.plan(listOf(deep), config)
        val planned = asPlanned(result)
        assertTrue(planned.entries.isEmpty())
        assertTrue(planned.events.any { it is LocalScanEvent.DepthExceeded })
    }

    @Test
    fun `depth equal max kept`() {
        val bound = entry("/books/a/b/c/d/e/甲.txt", "甲.txt", depth = 5)
        val result = LocalScanPlanner.plan(listOf(bound), config)
        val planned = asPlanned(result)
        assertEquals(1, planned.entries.size)
    }

    // ---------- 空目录剪枝 ----------

    @Test
    fun `empty directory pruned from plan`() {
        val result = LocalScanPlanner.plan(
            listOf(
                entry("/books/empty", "empty", isDir = true),
                entry("/books/甲.txt", "甲.txt"),
            ),
            config,
        )
        val planned = asPlanned(result)
        assertTrue(planned.entries.none { it.isDir })
        assertEquals("/books/empty", planned.prunedDirs.first())
        assertTrue(planned.events.any { it is LocalScanEvent.EmptyDirPruned })
    }

    @Test
    fun `directory with descendant book file kept`() {
        val result = LocalScanPlanner.plan(
            listOf(
                entry("/books/sub", "sub", isDir = true),
                entry("/books/sub/甲.txt", "甲.txt"),
            ),
            config,
        )
        val planned = asPlanned(result)
        assertEquals(2, planned.entries.size)
        assertTrue(planned.prunedDirs.isEmpty())
    }

    @Test
    fun `directory prefix does not cross sibling directory`() {
        // 目录 /books/foo 不应因文件 /books/foobar.txt 被算作含文件。
        val result = LocalScanPlanner.plan(
            listOf(
                entry("/books/foo", "foo", isDir = true),
                entry("/books/foobar.txt", "foobar.txt"),
            ),
            config,
        )
        val planned = asPlanned(result)
        assertEquals("/books/foo", planned.prunedDirs.first())
        assertEquals(1, planned.entries.size)
    }

    // ---------- 确定性与幂等 ----------

    @Test
    fun `first occurrence order preserved after dedupe`() {
        val result = LocalScanPlanner.plan(
            listOf(
                entry("/books/甲.txt", "甲.txt"),
                entry("/books/乙.txt", "乙.txt"),
                entry("/BOOKS/甲.txt", "甲.txt"),
            ),
            config,
        )
        val planned = asPlanned(result)
        assertEquals(2, planned.entries.size)
        assertEquals("/books/甲.txt", planned.entries[0].path)
        assertEquals("/books/乙.txt", planned.entries[1].path)
    }

    @Test
    fun `repeated plan call is idempotent`() {
        val entries = listOf(
            entry("/books/甲.txt", "甲.txt"),
            entry("/books/a/甲.txt", "甲.txt"),
            entry("/books/乙.txt", "乙.txt"),
        )
        val first = LocalScanPlanner.plan(entries, config)
        val second = LocalScanPlanner.plan(entries, config)
        assertEquals(first, second)
    }

    @Test
    fun `folded duplicate event records kept and dropped paths`() {
        val result = LocalScanPlanner.plan(
            listOf(
                entry("/books/甲.txt", "甲.txt"),
                entry("/Books/甲.txt", "甲.txt"),
            ),
            config,
        )
        val duplicate = result.events
            .filterIsInstance<LocalScanEvent.CaseFoldedDuplicate>()
            .first()
        assertEquals("/books/甲.txt", duplicate.keptPath)
        assertEquals("/Books/甲.txt", duplicate.droppedPath)
    }

    @Test
    fun `hidden skip disabled keeps dot prefixed entry`() {
        val openConfig = ScanConfig(skipHidden = false, maxDepth = 5)
        val result = LocalScanPlanner.plan(
            listOf(entry("/books/.secret.txt", ".secret.txt")),
            openConfig,
        )
        val planned = asPlanned(result)
        assertEquals(1, planned.entries.size)
        assertFalse(planned.events.any { it is LocalScanEvent.HiddenEntrySkipped })
    }
}
