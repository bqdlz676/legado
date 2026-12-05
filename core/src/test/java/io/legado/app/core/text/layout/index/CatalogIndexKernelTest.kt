package io.legado.app.core.text.layout.index

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 排版内核元数据索引单测：登记 / 查询 / 排序 / 重复留痕 / 非法标记 / 目录与兄弟依赖自检 /
 * 渲染对齐 / 空表安全 / 统计口径逐类断言。纯 JVM 夹具，不读资产、不联网、不依赖兄弟包。
 */
class CatalogIndexKernelTest {

    private fun meta(
        pkg: String,
        purpose: String = "排版用例",
        inputs: List<String> = emptyList(),
        outputs: List<String> = emptyList(),
        degrades: List<String> = emptyList(),
        siblingFree: Boolean = false,
    ): KernelMeta = KernelMeta(pkg, purpose, inputs, outputs, degrades, siblingFree)

    /** ① 登记后可按包名回查；未登记包返回 null。 */
    @Test
    fun `register and lookup by pkg`() {
        val catalog = KernelCatalog()
        catalog.register(meta("budget", purpose = "耗时预算"))
        catalog.register(meta("paginate", purpose = "分页"))

        assertEquals("耗时预算", catalog.byPkg("budget")?.purpose)
        assertEquals("分页", catalog.byPkg("paginate")?.purpose)
        assertNull(catalog.byPkg("missing"))
    }

    /** ② 全部条目按包名字典序稳定返回；乱序登记不改结果。 */
    @Test
    fun `all sorted by pkg ascending`() {
        val catalog = KernelCatalog()
        catalog.register(meta("zeta"))
        catalog.register(meta("alpha"))
        catalog.register(meta("mid"))

        assertEquals(listOf("alpha", "mid", "zeta"), catalog.all().map { it.pkg })
    }

    /** ③ 重复登记只留首次；重复件副本标 duplicated，首次留存条目不被污染，计数 +1。 */
    @Test
    fun `duplicate keeps first and marks duplicated copy`() {
        val catalog = KernelCatalog()
        val first = catalog.register(meta("budget", purpose = "首次用途"))
        val second = catalog.register(meta("budget", purpose = "重复用途"))

        assertEquals(1, catalog.size())
        assertEquals("首次用途", catalog.byPkg("budget")?.purpose)
        assertFalse(first.duplicated)
        assertTrue(second.duplicated)
        assertEquals(1, catalog.duplicatedCount)
    }

    /** ④ purpose 空白（含纯空格）标 invalid；非空白不标。 */
    @Test
    fun `blank purpose marks invalid`() {
        val blank = meta("budget", purpose = "   ")
        assertTrue(blank.invalid)

        val filled = meta("budget", purpose = "耗时预算")
        assertFalse(filled.invalid)
    }

    /** ⑤ 包名不在注入的目录名清单内，检出 DIR_MISMATCH 且整体不通过。 */
    @Test
    fun `dir mismatch detected`() {
        val catalog = KernelCatalog()
        catalog.register(meta("budget"))

        val result = CatalogCheck.check(catalog, dirNames = listOf("paginate", "toc"))

        assertFalse(result.ok)
        assertTrue(result.issues.any { it.code == IssueCode.DIR_MISMATCH && it.pkg == "budget" })
    }

    /** ⑥ siblingFree 为 true 却在 inputs 声明兄弟包，检出 SIBLING_DEP。 */
    @Test
    fun `siblingFree with sibling input detected`() {
        val catalog = KernelCatalog()
        catalog.register(meta("glyph", inputs = listOf("linebreak"), siblingFree = true))

        val result = CatalogCheck.check(catalog, dirNames = listOf("glyph", "linebreak"))

        assertFalse(result.ok)
        assertTrue(result.issues.any { it.code == IssueCode.SIBLING_DEP })
    }

    /** ⑦ 渲染行数与留存内核数一致。 */
    @Test
    fun `render line count matches kernel count`() {
        val catalog = KernelCatalog()
        listOf("alpha", "beta", "gamma").forEach { catalog.register(meta(it)) }

        assertEquals(3, CatalogRender.render(catalog).size)
    }

    /** ⑧ 注入列宽生效：包名列、用途列均补齐到指定宽度。 */
    @Test
    fun `injected alignment width pads columns`() {
        val catalog = KernelCatalog()
        catalog.register(meta("ab", purpose = "用途"))

        val line = CatalogRender.render(catalog, pkgWidth = 6, purposeWidth = 8).single()

        assertEquals("ab    ", line.take(6))
        assertTrue(line.contains("用途".padEnd(8)))
    }

    /** ⑨ 目录一致、无兄弟依赖、字段齐备时自检全通过。 */
    @Test
    fun `check passes when consistent`() {
        val catalog = KernelCatalog()
        catalog.register(
            meta(
                pkg = "budget",
                outputs = listOf("paginate"),
                degrades = listOf("NO_MOTION"),
                siblingFree = true,
            ),
        )

        val result = CatalogCheck.check(catalog, dirNames = listOf("budget"))

        assertTrue(result.ok)
        assertTrue(result.issues.isEmpty())
    }

    /** ⑩ 空表 + 空目录清单安全返回：不抛异常、自检通过、渲染空、统计归零、无 topDegraded。 */
    @Test
    fun `empty catalog returns safely`() {
        val catalog = KernelCatalog()

        val result = CatalogCheck.check(catalog, dirNames = emptyList())
        assertTrue(result.ok)
        assertTrue(CatalogRender.render(catalog).isEmpty())

        val stats = CatalogStatsFactory.summarize(catalog, result)
        assertEquals(0, stats.kernelCount)
        assertEquals(0, stats.duplicatedCount)
        assertEquals(0, stats.invalidCount)
        assertEquals(0, stats.issueCount)
        assertNull(stats.topDegraded)
    }

    /** ⑪ 统计与输入一致：内核数、重复数、非法数、问题数、降级最多内核逐项对账。 */
    @Test
    fun `stats match registered input`() {
        val catalog = KernelCatalog()
        catalog.register(meta("a", degrades = listOf("X", "Y")))
        catalog.register(meta("b", purpose = ""))
        catalog.register(meta("a", degrades = listOf("Z"))) // 重复投递

        val result = CatalogCheck.check(catalog, dirNames = listOf("a", "b"))
        val stats = CatalogStatsFactory.summarize(catalog, result)

        assertEquals(2, stats.kernelCount)
        assertEquals(1, stats.duplicatedCount)
        assertEquals(1, stats.invalidCount)
        assertEquals(1, stats.issueCount) // b 的 purpose 空白
        assertEquals("a", stats.topDegraded?.pkg)
    }

    /** 附：降级标记数并列时，topDegraded 取包名字典序最前者。 */
    @Test
    fun `top degraded tie broken by pkg ascending`() {
        val catalog = KernelCatalog()
        catalog.register(meta("zeta", degrades = listOf("A")))
        catalog.register(meta("alpha", degrades = listOf("B")))

        val stats = CatalogStatsFactory.summarize(catalog, CatalogCheck.check(catalog, listOf("alpha", "zeta")))

        assertEquals("alpha", stats.topDegraded?.pkg)
    }

    /** 附：pkg 为纯空白检出 EMPTY_FIELD，且不产生目录比对噪声。 */
    @Test
    fun `blank pkg reported as empty field only`() {
        val catalog = KernelCatalog()
        catalog.register(meta("   "))

        val result = CatalogCheck.check(catalog, dirNames = emptyList())

        assertFalse(result.ok)
        assertEquals(1, result.issues.size)
        assertEquals(IssueCode.EMPTY_FIELD, result.issues.single().code)
    }
}
