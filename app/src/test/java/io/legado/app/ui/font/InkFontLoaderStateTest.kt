package io.legado.app.ui.font

// CoroutineContext 属 kotlin.coroutines 标准库类型（kotlinx.coroutines 不重复导出）；
// 导入错包会致形参类型解析失败，dispatch 覆写签名对不上抽象成员。
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

/**
 * U9 字体加载器离主线程单测：
 *  - 后台预载未完成期间，首屏角色保持 Pending，主线程不探测注册表、落系统兜底；
 *  - 后台完成后状态切换为 Loaded，句柄随状态流下发；
 *  - 缺失 / 损坏 / 超体积分别落成 Missing / Failed / RejectedOversize，携带 reason（失败保留 cause）。
 *
 * 纯 JVM 跑通：资产源 / 句柄构造均走假实现，不触 Android 框架与 Typeface 句柄。
 */
class InkFontLoaderStateTest {

    private class FakeSource(
        val files: Map<String, ByteArray> = emptyMap(),
    ) : FontAssetSource {
        override fun listAssets(dir: String): List<String> =
            files.keys.map { it.substringAfterLast('/') }

        override fun assetSize(assetPath: String): Long? =
            files[assetPath]?.size?.toLong()

        override fun openAsset(assetPath: String): ByteArray? = files[assetPath]
    }

    private class FakeLoader(
        val handle: Any = MARKER_HANDLE,
        val failure: Throwable? = null,
    ) : FontHandleLoader {
        val loadCalls = AtomicInteger(0)

        override fun load(role: FontRole, assetPath: String, bytes: ByteArray): Any? {
            loadCalls.incrementAndGet()
            failure?.let { throw it }
            return handle
        }
    }

    /** 只排队不执行的 dispatcher：模拟后台任务尚未跑完，主线程路径保持未完成态。 */
    private class NoopDispatcher : CoroutineDispatcher() {
        val queued = mutableListOf<Runnable>()

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            queued.add(block)
        }

        fun runQueued() = queued.forEach { it.run() }
    }

    private companion object {
        val MARKER_HANDLE = Any()
        const val DIR = FontRole.ASSET_DIR
    }

    @Before
    fun setUp() {
        FontRegistry.resetForTest()
        InkFontLoader.resetForTest()
    }

    @Test
    fun `pending preload role stays on fallback without probing registry`() {
        val source = FakeSource(
            mapOf("$DIR/NotoSerifSC-Regular.otf" to ByteArray(40_000)),
        )
        val loader = FakeLoader()
        val dispatcher = NoopDispatcher()

        InkFontLoader.setupForTest(source, loader, dispatcher)

        // 后台尚未跑完：状态为 Pending，注册表未被探测，句柄构造器零调用——主线程不阻塞在资产 IO。
        assertTrue(InkFontLoader.stateOf(FontRole.BODY_SERIF) is FontRoleState.Pending)
        assertNull(FontRegistry.cachedResult(FontRole.BODY_SERIF))
        assertEquals(0, loader.loadCalls.get())
        assertFalse(InkFontLoader.isLoaded(FontRole.BODY_SERIF))
    }

    @Test
    fun `loaded subset swaps in after background completes`() {
        val source = FakeSource(
            mapOf("$DIR/NotoSerifSC-Regular.otf" to ByteArray(40_000)),
        )
        val loader = FakeLoader()

        InkFontLoader.setupForTest(source, loader, Dispatchers.Unconfined)

        val state = InkFontLoader.stateOf(FontRole.BODY_SERIF)
        assertTrue(state is FontRoleState.Loaded)
        val loaded = state as FontRoleState.Loaded
        assertSame(MARKER_HANDLE, loaded.handle)
        assertEquals("NotoSerifSC-Regular.otf", loaded.assetName)
        assertEquals(40_000L, loaded.bytes)
        assertTrue(InkFontLoader.isLoaded(FontRole.BODY_SERIF))
    }

    @Test
    fun `missing asset degrades to Missing with candidates and reason`() {
        val source = FakeSource(emptyMap())
        val loader = FakeLoader()

        InkFontLoader.setupForTest(source, loader, Dispatchers.Unconfined)

        val state = InkFontLoader.stateOf(FontRole.BODY_SERIF)
        assertTrue(state is FontRoleState.Missing)
        val missing = state as FontRoleState.Missing
        assertEquals(FontRole.BODY_SERIF.candidateAssets, missing.candidates)
        assertEquals("no candidate asset under $DIR", missing.reason)
        assertFalse(InkFontLoader.isLoaded(FontRole.BODY_SERIF))
        assertEquals(0, loader.loadCalls.get())
    }

    @Test
    fun `corrupt asset degrades to Failed carrying reason and cause`() {
        val failure = IOException("broken font")
        val source = FakeSource(
            mapOf("$DIR/NotoSerifSC-Regular.otf" to ByteArray(10_000)),
        )
        val loader = FakeLoader(failure = failure)

        InkFontLoader.setupForTest(source, loader, Dispatchers.Unconfined)

        val state = InkFontLoader.stateOf(FontRole.BODY_SERIF)
        assertTrue(state is FontRoleState.Failed)
        val failed = state as FontRoleState.Failed
        assertEquals("NotoSerifSC-Regular.otf", failed.assetName)
        assertEquals("broken font", failed.reason)
        assertSame(failure, failed.cause)
        assertFalse(InkFontLoader.isLoaded(FontRole.BODY_SERIF))
    }

    @Test
    fun `oversize subset degrades to RejectedOversize with budget`() {
        val oversize = ByteArray((FontRole.BODY_SUBSET_BUDGET_BYTES + 1).toInt())
        val source = FakeSource(
            mapOf("$DIR/NotoSerifSC-Regular.ttf" to oversize),
        )
        val loader = FakeLoader()

        InkFontLoader.setupForTest(source, loader, Dispatchers.Unconfined)

        val state = InkFontLoader.stateOf(FontRole.BODY_SERIF)
        assertTrue(state is FontRoleState.RejectedOversize)
        val rejected = state as FontRoleState.RejectedOversize
        assertEquals("NotoSerifSC-Regular.ttf", rejected.assetName)
        assertEquals(oversize.size.toLong(), rejected.bytes)
        assertEquals(FontRole.BODY_SUBSET_BUDGET_BYTES, rejected.budgetBytes)
        assertTrue(rejected.reason.isNotBlank())
        assertFalse(InkFontLoader.isLoaded(FontRole.BODY_SERIF))
        assertEquals(0, loader.loadCalls.get())
    }

    @Test
    fun `terminal state is observable from flow snapshot`() {
        val source = FakeSource(
            mapOf("$DIR/NotoSerifSC-Regular.otf" to ByteArray(30_000)),
        )
        InkFontLoader.setupForTest(source, FakeLoader(), Dispatchers.Unconfined)

        val snapshot = InkFontLoader.states.value
        assertTrue(snapshot.containsKey(FontRole.BODY_SERIF))
        assertTrue(snapshot[FontRole.BODY_SERIF] is FontRoleState.Loaded)
        assertTrue(snapshot.containsKey(FontRole.TITLE_SERIF))
    }
}
