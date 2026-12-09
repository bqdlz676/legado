package io.legado.app.ui.map.sandbox

import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import io.legado.app.help.data.DataAssets
import splitties.init.appCtx

/**
 * DEM 资产 Android 侧薄适配（ui/map/sandbox 独占，缺陷 D-APK-1 / D13）。
 *
 * 纯 JVM 采样核心 [DemTerrainElevation] 不碰 Android；本类只负责把 assets 灰度 PNG
 * 解码成 IntArray 网格再交给核心。D13 起装载走单例缓存 [DemTerrainCache]：
 * - [load] 只读缓存：命中直返；未命中先回落 [TerrainElevation.Flat] 并在
 *   [Dispatchers.Default] 后台触发一次解码，结果写回缓存，壳层重组后拿真值；
 * - 失败 / 资产缺失 / 栅格退化一律回落 Flat，降级日志全程只打一次，不反复刷 logcat；
 * - 进程内存紧张（[ComponentCallbacks2]）清空缓存，下次进入重解。
 *
 * 为什么解码后取 R 通道：8-bit 灰度 PNG 解码后 R=G=B，任一通道即灰度值；强制
 * ARGB_8888 避免 565 压缩丢掉低位灰度。
 */
object DemTerrainLoader {

    private const val TAG = "SandboxDem"

    /** DEM 资产路径单源；缓存键取它，沙盘 / 回放共用同一实例。 */
    const val ASSET_PATH = "map/china_height.png"

    /** 测试注入计数桩：非 null 时后台解码走本 lambda，不读 assets；生产保持 null。 */
    @Volatile
    var decodeOverride: (() -> TerrainElevation)? = null

    @Volatile
    private var failureLogged = false

    /**
     * 结构化后台作用域：SupervisorJob 可取消，解码不挂 UI 生命周期；
     * 禁 GlobalScope / 裸 Thread（路线 §六）。取消后由 [cancelPendingDecodes] 重建，
     * 避免作用域作废导致后续 `load` 无法再启动解码。
     */
    @Volatile
    private var scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /**
     * 对外取消入口：取消当前在飞的后台解码并重建作用域（进程退出 / 地图域销毁挂接用）。
     * 被取消的解码协程抛 [CancellationException]，缓存层原样上抛、不记成失败 Flat；
     * 重建后后续 `load` 仍可正常解码。当前单飞 + 一次性解码，屏幕离场不取消属有意预热，
     * 暂无生产调用点，登记为生命周期收口 seam（同 `decodeOverride` 豁免口径）。
     */
    fun cancelPendingDecodes() {
        scope.coroutineContext[Job]?.cancel()
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    }

    @Volatile
    private var callbacksRegistered = false

    /**
     * 读缓存高程栅格；命中直返，未命中回落平面地形并后台触发解码。
     *
     * 本函数不在组合期做同步解码：调用方在 DisposableEffect / 订阅链里调用，
     * 组合本身只读缓存状态，首帧先画 Flat 兜底，解码完成重组再换真值。
     */
    fun load(context: Context): TerrainElevation {
        DemTerrainCache.peek(ASSET_PATH)?.let { return it }
        ensureMemoryCallbacks()
        scope.launch {
            DemTerrainCache.decodeOnce(ASSET_PATH) {
                decodeOverride?.invoke() ?: decodeBlocking()
            }
        }
        return TerrainElevation.Flat
    }

    /**
     * 后台解码块：门面开流 → ARGB_8888 解码 → 取 R 通道灰度 → 交核心校验。
     *
     * 为什么走门面：`map/` 已排除出 APK，直读 AssetManager 会在缺件时抛 FileNotFoundException；
     * 经 [DataAssets] 后缺件返 null，本层回落 [TerrainElevation.Flat]——地形这一层不隆起、
     * 不抛到 Compose；首帧先画 Flat，后台解码出真值后缓存回写、壳层重组再换。
     */
    private fun decodeBlocking(): TerrainElevation {
        return try {
            val input = DataAssets.open(ASSET_PATH)
                ?: return fallback("DEM 资产缺失（门面返 null），回落平面地形")
            input.use { stream ->
                val options = BitmapFactory.Options().apply {
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                }
                val bitmap = BitmapFactory.decodeStream(stream, null, options)
                    ?: return fallback("decodeStream 返回 null（资产缺失或损坏）")
                val width = bitmap.width
                val height = bitmap.height
                val pixels = IntArray(width * height)
                bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
                bitmap.recycle()

                val gray = IntArray(pixels.size) { i -> (pixels[i] ushr 16) and 0xFF }
                val elevation = DemTerrainElevation.create(width, height, gray)
                if (elevation.degraded) fallback("栅格尺寸 / 内容退化") else elevation
            }
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            fallback("读取 DEM 资产异常: ${t.message}")
        }
    }

    private fun fallback(reason: String): TerrainElevation {
        if (!failureLogged) {
            failureLogged = true
            Log.w(TAG, "DEM 降级为平面地形：$reason")
        }
        return TerrainElevation.Flat
    }

    /** 挂接进程级内存回调：低内存 / 后台裁剪时清空 DEM 栅格缓存（二阶 2 内存口径）。 */
    private fun ensureMemoryCallbacks() {
        if (callbacksRegistered) return
        synchronized(this) {
            if (callbacksRegistered) return
            appCtx.registerComponentCallbacks(object : ComponentCallbacks2 {
                override fun onTrimMemory(level: Int) {
                    if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND) {
                        DemTerrainCache.clear()
                    }
                }

                override fun onLowMemory() {
                    DemTerrainCache.clear()
                }

                override fun onConfigurationChanged(config: Configuration) = Unit
            })
            callbacksRegistered = true
        }
    }
}
