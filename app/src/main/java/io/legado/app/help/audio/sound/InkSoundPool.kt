package io.legado.app.help.audio.sound

import android.content.Context

/**
 * 全局音效单例（F-40：`InkSoundPool` 是唯一 SoundPool 入口；全 App 交互统一调 [play]，
 * 禁分散 new SoundPool、禁各处自行 if 判断开关）。
 *
 * 装配与生命周期口径（patch188 接线）：
 * - **懒装配**：不在 `App.onCreate` 做重活；首次取用（[preload] / [ensureAttached] /
 *   面板试听触达）时按默认后端装配，已持有则不重复装配；
 * - **可注入**：测试 / 桥接层经 [attach] 换入自定义控制器（假播放器 / 假系统态），不新建第二份池；
 * - **高水位释放**：App 经 [handleTrimMemory] 在内存高水位档位释放后端；进程退出经 [release] 释放；
 * - **自恢复**：释放后再次取用自动按默认后端重建，暂存三态与前后台标记回灌；
 * - **前后台同步**：进程级监听经 [onForeground] / [onBackground] 同步运行时标记；
 * - 未装配期间所有入口静默 no-op，不抛异常。
 */
object InkSoundPool {

    @Volatile
    private var appContext: Context? = null

    private val runtime = SoundRuntime(factory = ::buildDefaultBackend)

    /** 预加载入口（规格 snippet：`preload(context)`）；缺控制器时按默认后端懒装配。 */
    fun preload(context: Context) {
        appContext = context.applicationContext
        runtime.preload()
    }

    /** 懒装配入口：仅确保后端已装配，不主动预加载资产；重复调用幂等。 */
    fun ensureAttached(context: Context) {
        appContext = context.applicationContext
        runtime.ensureAttached()
    }

    /**
     * 注入控制器：测试 / 桥接层替换默认后端；传入的控制器由调用方负责生命周期，
     * [release] 仅清单例持有的引用，不二次释放外部实例。
     */
    fun attach(controller: SoundController) {
        runtime.attach(controller)
    }

    /** 规格 snippet：`play("tap_button")`；未登记名或资产缺失静默 no-op。 */
    fun play(name: String) {
        val effect = SoundEffect.byEventKey(name) ?: return
        playEffect(effect)
    }

    /** 按枚举事件播放；试听委托端口与统一调用面共用本入口。 */
    fun playEffect(effect: SoundEffect) {
        runtime.play(effect)
    }

    /** 三态同步：设置页 / 底栏镜像落盘后回写全局控制器状态源。 */
    fun syncMode(mode: SoundMode) {
        runtime.syncMode(mode)
    }

    /** 生命周期：进入前台，供 App 前后台回调接线。 */
    fun onForeground() = runtime.onForeground()

    /** 生命周期：退到后台，供 App 前后台回调接线。 */
    fun onBackground() = runtime.onBackground()

    /** 内存修剪：达到高水位阈值释放后端；低水位不动。@return 是否触发释放。 */
    fun handleTrimMemory(level: Int): Boolean = runtime.handleTrimMemory(level)

    /** 释放全部音效资源并清空控制器引用。 */
    fun release() {
        runtime.release()
    }

    /** 当前是否已装配后端（只读观测；供桥接层 / 单测断言）。 */
    fun isAttached(): Boolean = runtime.isAttached

    /** 当前是否处于前台（只读观测）。 */
    fun isForeground(): Boolean = runtime.isForeground

    /** 当前持有控制器（只读观测；供桥接层 / 单测断言，不向外暴露可写引用）。 */
    internal fun currentController(): SoundController? =
        runtime.currentBackend() as? SoundController

    private fun buildDefaultBackend(): SoundController? {
        val appCtx = appContext?.applicationContext ?: appContext ?: return null
        val systemState = AndroidSystemAudioState(appCtx)
        val player = AndroidSoundPoolPlayer(appCtx)
        val controller = SoundController(
            player = player,
            systemState = systemState,
            clock = SoundClock { System.currentTimeMillis() },
        )
        // 装配即回灌持久化三态；缺失 / 未知档位由存储层回落默认全响。
        controller.mode = PrefSoundSettingStore(appCtx).mode()
        return controller
    }
}
