package io.legado.app.ui.font

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * WB213 回归 pin · 字体注册表决策表现状锁定（只钉既有行为，不新增口径）。
 *
 * 被钉对象：[FontRegistry] / [FontRole] / [FontLoadResult]。
 * 既有行为由 [FontRegistryTest] 覆盖命中 / 缺失 / 损坏 / 超体积主路径，本件只补钉：
 * 目录与体积常量取值、未探测缓存为空、openAsset 读空失败、句柄构造返回 null 失败、
 * 候选文件名大小写不敏感、超体积提前拦截不读字节、分角色缓存隔离、缺失态角色与兜底族。
 * 断言逐条注释注明源码行号；纯 JVM 驱动，不引用 Android 类型。
 */
class FontPinRegistryContractTest {

    private class FakeSource(
        val files: Map<String, ByteArray> = emptyMap(),
        var openCalls: Int = 0,
    ) : FontAssetSource {
        override fun listAssets(dir: String): List<String> =
            files.keys.map { it.substringAfterLast('/') }

        override fun assetSize(assetPath: String): Long? =
            files[assetPath]?.size?.toLong()

        override fun openAsset(assetPath: String): ByteArray? {
            openCalls++
            return files[assetPath]
        }
    }

    private class FakeLoader(val handle: Any? = MARKER_HANDLE) : FontHandleLoader {
        var loadCalls = 0

        override fun load(role: FontRole, assetPath: String, bytes: ByteArray): Any? {
            loadCalls++
            return handle
        }
    }

    private companion object {
        val MARKER_HANDLE = Any()
        const val DIR = FontRole.ASSET_DIR
    }

    @Before
    fun setUp() {
        FontRegistry.resetForTest()
    }

    // ---------- 契约常量取值（钉现状，不新增口径） ----------

    @Test
    fun `pin asset dir constant is fonts`() {
        // 钉现状：FontRole.kt:150 ASSET_DIR 内置资产目录相对路径 "fonts"
        assertEquals("fonts", FontRole.ASSET_DIR)
    }

    @Test
    fun `pin body subset budget is 200kb`() {
        // 钉现状：FontRole.kt:138 BODY_SUBSET_BUDGET_BYTES 正文子集红线 200KB
        assertEquals(200L * 1024, FontRole.BODY_SUBSET_BUDGET_BYTES)
    }

    @Test
    fun `pin number subset budget is 20kb`() {
        // 钉现状：FontRole.kt:144 NUMBER_SUBSET_BUDGET_BYTES 数字极小子集红线 20KB
        assertEquals(20L * 1024, FontRole.NUMBER_SUBSET_BUDGET_BYTES)
    }

    // ---------- 缓存编排 ----------

    @Test
    fun `pin cached result is null before probe`() {
        // 钉现状：FontRegistry.kt:37 cachedResult 未探测过返回 null，不预置默认结果
        assertNull(FontRegistry.cachedResult(FontRole.MONO))
    }

    @Test
    fun `pin distinct roles hold independent cache entries`() {
        // 钉现状：FontRegistry.kt:20 缓存按 FontRole 分键；FontRegistry.kt:30-32 命中即返回、未命中才装载
        val source = FakeSource(emptyMap())
        val loader = FakeLoader()

        FontRegistry.resolve(FontRole.BODY_SERIF, source, loader)
        FontRegistry.resolve(FontRole.MONO, source, loader)

        val body = FontRegistry.cachedResult(FontRole.BODY_SERIF)
        val mono = FontRegistry.cachedResult(FontRole.MONO)
        assertNotNull(body)
        assertNotNull(mono)
        assertNotSameEntry(body!!, mono!!)
    }

    // ---------- 拒绝 / 失败分支 ----------

    @Test
    fun `pin open asset null is load failure`() {
        // 钉现状：FontRegistry.kt:70-73 openAsset 读不到字节落 LoadFailed，不向上抛
        val files = mapOf("$DIR/JetBrainsMono-Regular.ttf" to ByteArray(8_000))
        val source = object : FontAssetSource {
            override fun listAssets(dir: String): List<String> =
                files.keys.map { it.substringAfterLast('/') }

            override fun assetSize(assetPath: String): Long? = 8_000L

            override fun openAsset(assetPath: String): ByteArray? = null
        }
        val loader = FakeLoader()

        val result = FontRegistry.resolve(FontRole.MONO, source, loader)

        assertTrue(result is FontLoadResult.LoadFailed)
        assertEquals(FontRole.MONO, (result as FontLoadResult.LoadFailed).role)
        assertEquals(0, loader.loadCalls)
    }

    @Test
    fun `pin loader null handle is load failure`() {
        // 钉现状：FontRegistry.kt:75-79 句柄构造返回 null 落 LoadFailed；返回 null 与抛异常同口径
        val source = FakeSource(
            mapOf("$DIR/NotoSansSC-Light.ttf" to ByteArray(10_000)),
        )
        val loader = FakeLoader(handle = null)

        val result = FontRegistry.resolve(FontRole.LABEL_SANS, source, loader)

        assertTrue(result is FontLoadResult.LoadFailed)
        assertEquals(FontRole.LABEL_SANS, (result as FontLoadResult.LoadFailed).role)
        assertEquals(1, loader.loadCalls)
    }

    @Test
    fun `pin oversize rejects before opening asset and constructing handle`() {
        // 钉现状：FontRegistry.kt:64-68 超体积红线直接拒，不读字节、不构造句柄
        val oversize = ByteArray((FontRole.BODY_SUBSET_BUDGET_BYTES + 1).toInt())
        val source = FakeSource(mapOf("$DIR/NotoSerifSC-Regular.ttf" to oversize))
        val loader = FakeLoader()

        val result = FontRegistry.resolve(FontRole.BODY_SERIF, source, loader)

        assertTrue(result is FontLoadResult.RejectedOversize)
        assertEquals(0, source.openCalls)
        assertEquals(0, loader.loadCalls)
    }

    // ---------- 候选匹配口径 ----------

    @Test
    fun `pin candidate match is case insensitive`() {
        // 钉现状：FontRegistry.kt:53-55 候选按名义文件名匹配，equals ignoreCase = true
        val source = FakeSource(
            mapOf("$DIR/NotoSerifSC-Regular.OTF" to ByteArray(30_000)),
        )
        val loader = FakeLoader()

        val result = FontRegistry.resolve(FontRole.BODY_SERIF, source, loader)

        assertTrue(result is FontLoadResult.Loaded)
        assertEquals("NotoSerifSC-Regular.OTF", (result as FontLoadResult.Loaded).assetName)
    }

    @Test
    fun `pin missing asset reports role and serif fallback`() {
        // 钉现状：FontRegistry.kt:55 无候选命中落 MissingAsset；FontLoadResult.kt:32-36 fallback 取 role.fallback
        val source = FakeSource(emptyMap())
        val loader = FakeLoader()

        val result = FontRegistry.resolve(FontRole.BODY_SERIF, source, loader)

        assertTrue(result is FontLoadResult.MissingAsset)
        assertEquals(FontRole.BODY_SERIF, (result as FontLoadResult.MissingAsset).role)
        assertEquals(FontFallbackKind.SERIF, result.fallback)
    }

    private fun assertNotSameEntry(a: FontLoadResult, b: FontLoadResult) {
        // 分角色缓存条目互不顶替：两个 MissingAsset 是各自角色的独立实例
        assertTrue(a !== b)
    }
}
