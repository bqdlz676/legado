package io.legado.app.ui.font

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * WB232 回归 pin2 · 字体注册表决策表未钉分支现状锁定（只钉既有行为，不新增口径）。
 *
 * 被钉对象：[FontRegistry] / [FontLoadResult]。
 * 既有行为由 [FontRegistryTest] 与 WB213 [FontPinRegistryContractTest] 覆盖命中 / 缺失 /
 * 损坏 / 超体积 / 候选优先级 / 缓存隔离 / 句柄 null 主路径，本件只补钉既有件未钉的异常分支：
 * 列目录抛异常降级空清单、体积探测抛异常落失败、读字节抛异常落失败且不构造句柄、
 * 体积等于红线不拒、无体积红线角色不触超体积闸、失败态带回角色 / 文件名 / 原因。
 * 断言逐条注释注明源码行号；纯 JVM 驱动，不引用 Android 类型。
 */
class FontPin2RegistryContractTest {

    private class FakeSource(
        val files: Map<String, ByteArray> = emptyMap(),
        var listThrows: Boolean = false,
        var sizeThrows: Boolean = false,
        var openThrows: Boolean = false,
        var openReturnsNull: Boolean = false,
        var openCalls: Int = 0,
    ) : FontAssetSource {
        override fun listAssets(dir: String): List<String> {
            if (listThrows) throw java.io.IOException("list assets boom")
            return files.keys.map { it.substringAfterLast('/') }
        }

        override fun assetSize(assetPath: String): Long? {
            if (sizeThrows) throw java.io.IOException("asset size boom")
            return files[assetPath]?.size?.toLong()
        }

        override fun openAsset(assetPath: String): ByteArray? {
            openCalls++
            if (openThrows) throw java.io.IOException("open asset boom")
            if (openReturnsNull) return null
            return files[assetPath]
        }
    }

    private class FakeLoader(val handle: Any = MARKER_HANDLE) : FontHandleLoader {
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

    // ---------- 异常兜底分支（既有件未钉） ----------

    @Test
    fun `pin list assets throw degrades to missing asset`() {
        // 钉现状：FontRegistry.kt:49-50 listAssets 抛异常 runCatching 降级空清单，不向上抛
        // 钉现状：FontRegistry.kt:53-55 空清单无候选命中落 MissingAsset
        val source = FakeSource(
            mapOf("$DIR/NotoSerifSC-Regular.ttf" to ByteArray(30_000)),
            listThrows = true,
        )
        val loader = FakeLoader()

        val result = FontRegistry.resolve(FontRole.BODY_SERIF, source, loader)

        assertTrue(result is FontLoadResult.MissingAsset)
        assertEquals(FontRole.BODY_SERIF, (result as FontLoadResult.MissingAsset).role)
        assertEquals(0, source.openCalls)
        assertEquals(0, loader.loadCalls)
    }

    @Test
    fun `pin asset size throw is load failure`() {
        // 钉现状：FontRegistry.kt:59 assetSize 抛异常 runCatching getOrNull 取 null
        // 钉现状：FontRegistry.kt:60-62 落 LoadFailed，带回角色与候选文件名
        val source = FakeSource(
            mapOf("$DIR/NotoSansSC-Light.ttf" to ByteArray(10_000)),
            sizeThrows = true,
        )
        val loader = FakeLoader()

        val result = FontRegistry.resolve(FontRole.LABEL_SANS, source, loader)

        assertTrue(result is FontLoadResult.LoadFailed)
        val failed = result as FontLoadResult.LoadFailed
        assertEquals(FontRole.LABEL_SANS, failed.role)
        assertEquals("NotoSansSC-Light.ttf", failed.assetName)
        assertTrue(failed.cause.message.orEmpty().isNotBlank())
        assertEquals(0, loader.loadCalls)
    }

    @Test
    fun `pin open asset throw is load failure without loader call`() {
        // 钉现状：FontRegistry.kt:70-73 openAsset 抛异常 getOrNull 取 null 落 LoadFailed
        // 钉现状：FontRegistry.kt:75 失败口径下 loader.load 不被调用（不构造句柄）
        val source = FakeSource(
            mapOf("$DIR/JetBrainsMono-Regular.ttf" to ByteArray(8_000)),
            openThrows = true,
        )
        val loader = FakeLoader()

        val result = FontRegistry.resolve(FontRole.MONO, source, loader)

        assertTrue(result is FontLoadResult.LoadFailed)
        assertEquals(FontRole.MONO, (result as FontLoadResult.LoadFailed).role)
        assertEquals(0, loader.loadCalls)
    }

    // ---------- 体积红线边界 ----------

    @Test
    fun `pin size exactly at budget stays loaded`() {
        // 钉现状：FontRegistry.kt:65 仅 size > budget 才拒，等于红线本值不触超体积闸
        // 钉现状：FontRole.kt:138 正文红线 200KB；FontRegistry.kt:81 命中落 Loaded
        val atBudget = ByteArray(FontRole.BODY_SUBSET_BUDGET_BYTES.toInt())
        val source = FakeSource(mapOf("$DIR/NotoSerifSC-Regular.ttf" to atBudget))
        val loader = FakeLoader()

        val result = FontRegistry.resolve(FontRole.BODY_SERIF, source, loader)

        assertTrue(result is FontLoadResult.Loaded)
        assertEquals(FontRole.BODY_SUBSET_BUDGET_BYTES, (result as FontLoadResult.Loaded).bytes)
    }

    @Test
    fun `pin role without budget gate admits oversized bytes`() {
        // 钉现状：FontRegistry.kt:64 maxSubsetBytes 为 null 时空过体积红线闸（沿用既有实现，不新增口径）
        // 钉现状：FontRole.kt:105 LABEL_SANS maxSubsetBytes = null；:131 MONO 同为 null
        val big = ByteArray((FontRole.BODY_SUBSET_BUDGET_BYTES + 50L * 1024).toInt())
        val source = FakeSource(mapOf("$DIR/NotoSansSC-Light.ttf" to big))
        val loader = FakeLoader()

        val result = FontRegistry.resolve(FontRole.LABEL_SANS, source, loader)

        assertTrue(result is FontLoadResult.Loaded)
        assertEquals(big.size.toLong(), (result as FontLoadResult.Loaded).bytes)
    }

    // ---------- 失败态字段回传 ----------

    @Test
    fun `pin load failure keeps role asset name and cause`() {
        // 钉现状：FontRegistry.kt:71-73 openAsset 读不到字节落 LoadFailed；FontLoadResult.kt:49-53 字段回传
        val source = FakeSource(
            mapOf("$DIR/NotoSansSC-Light.ttf" to ByteArray(10_000)),
            openReturnsNull = true,
        )
        val loader = FakeLoader()

        val result = FontRegistry.resolve(FontRole.LABEL_SANS, source, loader)

        assertTrue(result is FontLoadResult.LoadFailed)
        val failed = result as FontLoadResult.LoadFailed
        assertEquals(FontRole.LABEL_SANS, failed.role)
        assertEquals("NotoSansSC-Light.ttf", failed.assetName)
        assertTrue(failed.cause is java.io.IOException)
    }
}
