package io.legado.app.ui.exportmd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WB333 · 图片路径重写与缺图占位裁决器单测（纯 JVM，不拉起 Android / Compose 运行时）。
 *
 * 覆盖：本地重写拼目录前缀、外链原样保留、外链与本地混存分态、空清单拒绝、目标目录空白
 * 拒绝、目标目录穿越拒绝、本地路径穿越拒绝、同来源重复引用只出一条映射并记次数、
 * 不同目录同名落盘名加序、缺图按模板填占位、缺图无模板拒绝、空白条目拒绝、绝对路径拒绝、
 * 外链不套目录前缀、幂等、尾斜杠归一、占位令牌只取末段文件名、缺图不计入本地重写、
 * 重复缺图单条占位、重复引用留痕；断言落到具体路径 / 名称 / 次数与拒绝分支，均可失败。
 * 夹具数值由规则直推锁定；未据此声称编译 / 单测通过（A 段禁本地编译与跑测）。
 */
class MarkdownPathRewriterTest {

    private fun rewrite(
        vararg refs: MarkdownImageRef,
        dir: String = "images",
        template: String = "[缺图:{name}]",
    ): MarkdownPathVerdict = MarkdownPathRewriter.rewrite(refs.toList(), dir, template)

    /** 取成功结论助手；非成功态由调用方先用分支断言锁定。 */
    private fun asRewritten(verdict: MarkdownPathVerdict): MarkdownPathVerdict.Rewritten =
        verdict as MarkdownPathVerdict.Rewritten

    // ---------- 主路径：本地重写与外链保留 ----------

    @Test
    fun `local image rewrites under target directory`() {
        val verdict = rewrite(MarkdownImageRef("chapter/photo.png", present = true))

        val rewritten = asRewritten(verdict)
        val mapping = rewritten.mappings.first() as MarkdownImageMapping.LocalRewritten
        assertEquals("chapter/photo.png", mapping.source)
        assertEquals("photo.png", mapping.storedName)
        assertEquals("images/photo.png", mapping.rewrittenPath)
        assertEquals(1, mapping.occurrences)
    }

    @Test
    fun `external url retained unchanged`() {
        val verdict = rewrite(MarkdownImageRef("https://example.com/assets/cover.png", present = true))

        val rewritten = asRewritten(verdict)
        val mapping = rewritten.mappings.first() as MarkdownImageMapping.ExternalRetained
        assertEquals("https://example.com/assets/cover.png", mapping.source)
    }

    @Test
    fun `mixed external and local split by disposition`() {
        val verdict = rewrite(
            MarkdownImageRef("https://cdn.example.com/a.png", present = true),
            MarkdownImageRef("local/b.png", present = true),
        )

        val rewritten = asRewritten(verdict)
        assertEquals(2, rewritten.mappings.size)
        assertTrue(rewritten.mappings[0] is MarkdownImageMapping.ExternalRetained)
        assertTrue(rewritten.mappings[1] is MarkdownImageMapping.LocalRewritten)
    }

    // ---------- 边界：清单与目标目录 ----------

    @Test
    fun `empty image list rejected`() {
        val verdict = MarkdownPathRewriter.rewrite(emptyList(), "images", "")

        assertTrue(verdict is MarkdownPathVerdict.EmptyImageList)
    }

    @Test
    fun `blank target dir rejected`() {
        val verdict = rewrite(MarkdownImageRef("a.png", present = true), dir = "   ")

        assertTrue(verdict is MarkdownPathVerdict.BlankTargetDir)
    }

    @Test
    fun `target dir with traversal segment rejected`() {
        val verdict = rewrite(MarkdownImageRef("a.png", present = true), dir = "../images")

        assertTrue(verdict is MarkdownPathVerdict.TraversalPath)
    }

    @Test
    fun `local source with traversal segment rejected`() {
        val verdict = rewrite(MarkdownImageRef("chapter/../../secret.png", present = true))

        assertTrue(verdict is MarkdownPathVerdict.TraversalPath)
    }

    @Test
    fun `blank source entry rejected`() {
        val verdict = rewrite(MarkdownImageRef("   ", present = true))

        assertTrue(verdict is MarkdownPathVerdict.MalformedSource)
    }

    @Test
    fun `absolute local path rejected`() {
        val verdict = rewrite(MarkdownImageRef("/sdcard/book/a.png", present = true))

        assertTrue(verdict is MarkdownPathVerdict.MalformedSource)
    }

    // ---------- 去重与同名避让 ----------

    @Test
    fun `same source repeated maps once with occurrence count`() {
        val verdict = rewrite(
            MarkdownImageRef("dup.png", present = true),
            MarkdownImageRef("dup.png", present = true),
        )

        val rewritten = asRewritten(verdict)
        assertEquals(1, rewritten.mappings.size)
        val mapping = rewritten.mappings.first() as MarkdownImageMapping.LocalRewritten
        assertEquals(2, mapping.occurrences)
    }

    @Test
    fun `same basename from different sources get suffixed stored name`() {
        val verdict = rewrite(
            MarkdownImageRef("a/x.png", present = true),
            MarkdownImageRef("b/x.png", present = true),
        )

        val rewritten = asRewritten(verdict)
        val first = rewritten.mappings[0] as MarkdownImageMapping.LocalRewritten
        val second = rewritten.mappings[1] as MarkdownImageMapping.LocalRewritten
        assertEquals("x.png", first.storedName)
        assertEquals("x(2).png", second.storedName)
        assertEquals("images/x.png", first.rewrittenPath)
        assertEquals("images/x(2).png", second.rewrittenPath)
    }

    @Test
    fun `note records repeated reference once`() {
        val verdict = rewrite(
            MarkdownImageRef("dup.png", present = true),
            MarkdownImageRef("dup.png", present = true),
        )

        val rewritten = asRewritten(verdict)
        assertTrue(rewritten.notes.any { it.contains("重复引用") })
    }

    // ---------- 缺图占位 ----------

    @Test
    fun `missing image filled from placeholder template`() {
        val verdict = rewrite(
            MarkdownImageRef("lost/x.png", present = false),
            template = "缺失图：{name}",
        )

        val rewritten = asRewritten(verdict)
        val mapping = rewritten.mappings.first() as MarkdownImageMapping.MissingPlaceholder
        assertEquals("缺失图：x.png", mapping.placeholder)
    }

    @Test
    fun `missing image without placeholder template rejected`() {
        val verdict = rewrite(MarkdownImageRef("lost/x.png", present = false), template = "")

        assertTrue(verdict is MarkdownPathVerdict.MissingWithoutPlaceholder)
    }

    @Test
    fun `placeholder token replaced with basename only`() {
        val verdict = rewrite(
            MarkdownImageRef("deep/dir/photo.jpg", present = false),
            template = "[缺:{name}]",
        )

        val rewritten = asRewritten(verdict)
        val mapping = rewritten.mappings.first() as MarkdownImageMapping.MissingPlaceholder
        assertEquals("[缺:photo.jpg]", mapping.placeholder)
    }

    @Test
    fun `missing entry excluded from local rewritten mappings`() {
        val verdict = rewrite(
            MarkdownImageRef("ok.png", present = true),
            MarkdownImageRef("gone.png", present = false),
        )

        val rewritten = asRewritten(verdict)
        val local = rewritten.mappings.filterIsInstance<MarkdownImageMapping.LocalRewritten>()
        val missing = rewritten.mappings.filterIsInstance<MarkdownImageMapping.MissingPlaceholder>()
        assertEquals(1, local.size)
        assertEquals(1, missing.size)
        assertEquals("ok.png", local.first().source)
    }

    @Test
    fun `duplicate missing source keeps one placeholder entry`() {
        val verdict = rewrite(
            MarkdownImageRef("gone.png", present = false),
            MarkdownImageRef("gone.png", present = false),
        )

        val rewritten = asRewritten(verdict)
        assertEquals(1, rewritten.mappings.size)
        val mapping = rewritten.mappings.first() as MarkdownImageMapping.MissingPlaceholder
        assertEquals(2, mapping.occurrences)
    }

    // ---------- 确定性与归一 ----------

    @Test
    fun `external mapping keeps original source without target prefix`() {
        val verdict = rewrite(MarkdownImageRef("https://x.example/a.png", present = false))

        val rewritten = asRewritten(verdict)
        val mapping = rewritten.mappings.first() as MarkdownImageMapping.ExternalRetained
        assertFalse(mapping.source.startsWith("images/"))
    }

    @Test
    fun `rewrite result is idempotent across calls`() {
        val refs = listOf(
            MarkdownImageRef("a/x.png", present = true),
            MarkdownImageRef("https://x.example/y.png", present = true),
        )

        val first = MarkdownPathRewriter.rewrite(refs, "images", "[缺图:{name}]")
        val second = MarkdownPathRewriter.rewrite(refs, "images", "[缺图:{name}]")
        val firstSources = asRewritten(first).mappings.map { it.source }
        val secondSources = asRewritten(second).mappings.map { it.source }
        assertEquals(firstSources, secondSources)
    }

    @Test
    fun `target dir trailing slash normalized to single slash`() {
        val verdict = rewrite(MarkdownImageRef("a.png", present = true), dir = "images/")

        val rewritten = asRewritten(verdict)
        val mapping = rewritten.mappings.first() as MarkdownImageMapping.LocalRewritten
        assertEquals("images/a.png", mapping.rewrittenPath)
    }
}
