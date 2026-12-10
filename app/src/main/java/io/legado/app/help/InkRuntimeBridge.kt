package io.legado.app.help

import android.app.Activity
import android.app.Application
import android.os.Bundle
import io.legado.app.help.audio.sound.InkSoundPool
import io.legado.app.help.audio.sound.PrefSoundSettingStore
import io.legado.app.help.candlelight.CandlelightRuntime

/**
 * 进程级运行时接线（patch188 生命周期 / 主题联动）。
 *
 * 口径：
 * - **懒装配**：不在 `Application.onCreate` 装配音效池；池首次取用（播放 / 面板试听 / 预加载）
 *   时自行 attach，本桥只做状态同步与释放；
 * - **既有监听方式**：复用 [Application.ActivityLifecycleCallbacks]（与既有 `LifecycleHelp`
 *   同一方式），不新增 lifecycle-process 依赖；
 * - **前后台判定**：started 计数 0→1 进入前台，1→0 退到后台；
 * - **进入前台**：回灌持久化音效三态到运行时、标记烛光前台；未装配时三态由运行时暂存；
 * - **退到后台**：音效池标记后台、烛光标记后台；烛光为纯渲染层，后台不释放资产；
 * - **高水位修剪 / 退出**：[onTrimMemory] 达高水位阈值释放音效池；[onTerminate] 释放；
 * - 状态异常走可观测口径（未装配 no-op），不上抛崩溃。
 */
object InkRuntimeBridge : Application.ActivityLifecycleCallbacks {

    private var startedCount = 0

    /** 在 `App.onCreate` 注册；只做回调登记，不触发任何装配。 */
    fun attach(application: Application) {
        application.registerActivityLifecycleCallbacks(this)
    }

    /** 内存修剪接线：达高水位阈值释放音效池；低水位不动。 */
    fun onTrimMemory(level: Int) {
        InkSoundPool.handleTrimMemory(level)
    }

    /** 进程退出接线：释放音效池并把烛光标记为后台。 */
    fun onTerminate() {
        InkSoundPool.release()
        CandlelightRuntime.onBackground()
    }

    override fun onActivityStarted(activity: Activity) {
        val wasBackground = startedCount == 0
        startedCount++
        if (wasBackground) onEnterForeground(activity)
    }

    override fun onActivityStopped(activity: Activity) {
        if (startedCount > 0) startedCount--
        if (startedCount == 0) onEnterBackground()
    }

    private fun onEnterForeground(activity: Activity) {
        InkSoundPool.syncMode(PrefSoundSettingStore(activity).mode())
        InkSoundPool.onForeground()
        CandlelightRuntime.onForeground()
    }

    private fun onEnterBackground() {
        InkSoundPool.onBackground()
        CandlelightRuntime.onBackground()
    }

    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit

    override fun onActivityResumed(activity: Activity) = Unit

    override fun onActivityPaused(activity: Activity) = Unit

    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit

    override fun onActivityDestroyed(activity: Activity) = Unit
}
