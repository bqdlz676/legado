package io.legado.app.help.audio.sound

/**
 * 音效运行时后端端口：由 [SoundController] 适配；单测用假后端驱动生命周期状态机。
 *
 * 纯 Kotlin，不依赖 Android 类；播放 / 预加载 / 释放 / 前后台回调全部经此端口收口。
 */
interface SoundRuntimeBackend {

    /** 全局三态；未装配时由运行时暂存，装配后回写。 */
    var mode: SoundMode

    /** 预加载后端全部音效资产。 */
    fun preload()

    /** 播放单个已解析事件；返回策略判定结果，供运行时观测抑制原因。 */
    fun play(effect: SoundEffect): PolicyResult

    /** 生命周期：进入前台。 */
    fun onForeground()

    /** 生命周期：退到后台。 */
    fun onBackground()

    /** 释放后端流槽位与已加载资产。 */
    fun release()
}

/**
 * 音效运行时生命周期状态机（纯 JVM，零 Android / Compose 依赖，可单测手推）。
 *
 * 状态口径（patch188 生命周期接线）：
 *  - **未装配（detached）**：后端 null；播放 / 前后台同步 / 三态回写均为 no-op，不抛异常；
 *  - **懒装配**：首次取用（[ensureAttached] / [preload]）按工厂重建后端；已持有则不重复装配；
 *  - **高水位修剪**：[handleTrimMemory] 达到高水位阈值即释放后端；低水位不动；
 *  - **自恢复**：释放后再次取用，[ensureAttached] 按工厂重建；暂存的三态与前后台标记回灌新后端；
 *  - **可重装配**：[attach] 换入外部后端前先释放旧后端，不二次释放外部实例。
 *
 * 本类不读 SharedPreferences、不碰系统服务；持久化三态由调用方经 [syncMode] 灌入。
 */
class SoundRuntime(
    private val factory: (() -> SoundRuntimeBackend?)? = null,
) {

    @Volatile
    private var backend: SoundRuntimeBackend? = null

    @Volatile
    private var foreground = true

    @Volatile
    private var pendingMode: SoundMode? = null

    /** 当前是否已装配后端（只读观测；供桥接层 / 单测断言）。 */
    val isAttached: Boolean get() = backend != null

    /** 当前是否处于前台（只读观测）。 */
    val isForeground: Boolean get() = foreground

    /** 暂存的三态（未装配期间同步进来的档位；装配后回写后端）。 */
    val pendingSyncMode: SoundMode? get() = pendingMode

    /** 当前持有后端（只读观测；不向外暴露可写引用）。 */
    internal fun currentBackend(): SoundRuntimeBackend? = backend

    /**
     * 懒装配：后端缺失时按工厂重建；已持有直接返回。
     * @return 本次是否新装配。
     */
    fun ensureAttached(): Boolean {
        if (backend != null) return false
        synchronized(this) {
            if (backend != null) return false
            val fresh = factory?.invoke() ?: return false
            attachBackend(fresh)
            return true
        }
    }

    /** 预加载：未装配先按工厂装配，再交后端预加载。 */
    fun preload() {
        ensureAttached()
        backend?.preload()
    }

    /** 注入后端：先释放旧后端再换入；外部实例的生命周期由调用方负责。 */
    fun attach(backend: SoundRuntimeBackend) {
        synchronized(this) {
            this.backend?.release()
            attachBackend(backend)
        }
    }

    /** 事件入口：未装配静默 no-op，不崩。 */
    fun play(effect: SoundEffect) {
        backend?.play(effect)
    }

    /** 三态同步：未装配先暂存，装配后回写后端。 */
    fun syncMode(mode: SoundMode) {
        pendingMode = mode
        backend?.mode = mode
    }

    /** 生命周期：进入前台；未装配只记录标记，不触发装配。 */
    fun onForeground() {
        foreground = true
        backend?.onForeground()
    }

    /** 生命周期：退到后台；未装配只记录标记，不触发装配。 */
    fun onBackground() {
        foreground = false
        backend?.onBackground()
    }

    /**
     * 高水位内存修剪。
     * @return 是否触发释放。
     */
    fun handleTrimMemory(level: Int): Boolean {
        if (level < HIGH_TRIM_LEVEL) return false
        release()
        return true
    }

    /** 释放后端并清空引用；幂等，重复调用不抛。 */
    fun release() {
        synchronized(this) {
            backend?.release()
            backend = null
        }
    }

    private fun attachBackend(fresh: SoundRuntimeBackend) {
        pendingMode?.let { fresh.mode = it }
        if (!foreground) fresh.onBackground()
        backend = fresh
    }

    companion object {
        /**
         * 高水位阈值：对齐 `ComponentCallbacks2.TRIM_MEMORY_MODERATE`（40）及以上
         * （后台中等 / 完整回收档位）；低于此值（运行期 5 / 10 / 15、后台 20）不释放。
         */
        const val HIGH_TRIM_LEVEL: Int = 40
    }
}
