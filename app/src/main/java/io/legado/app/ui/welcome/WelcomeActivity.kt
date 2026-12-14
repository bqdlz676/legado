package io.legado.app.ui.welcome

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import io.legado.app.ui.font.InkFontLoader
import io.legado.app.ui.main.MainActivity
import io.legado.app.ui.main.splash.X40SplashScene
import io.legado.app.ui.perf.AppStartupTrace

/**
 * 落文 · 启动动画宿主（ui/welcome 独占）。
 *
 * 本页由 [X40SplashScene] 纯 Compose 自绘切片-01 固定 2.8s 时间线：墨滴坠落 → 炸裂回聚成
 * 竖排「落 / 文」→ 金粉爆 → 远山雾气 → 暖金线收束金点 → 落款淡出；任意点击 / 滑动可立即
 * 打断直进主界面。不放进度条 / 转圈 / 版本号 / Logo，不检测网络、不播放声音（启动动画原文「不做的」）。
 *
 * 导航说明：最后阅读直达分支（旧版 lastReadBook → ReadBookActivity）属共享入口接线，
 * 留主控 merge 时接回；本类只负责动画收口后落 [MainActivity]——B2 Compose 主壳宿主，
 * 默认书架槽（动画收口必进书架，不等待后台初始化）。
 */
open class WelcomeActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 启动分段打点开启：与书架首帧配对，对账「首帧 → 书架可见」是否落在 2.8s 红线内；
        // 打点幂等，重复进入只记首次时刻，不另开销。
        AppStartupTrace.enabled = true
        AppStartupTrace.mark(AppStartupTrace.Mark.FIRST_ACTIVITY_CREATE)
        // 已在前台被桌面再次拉起：不重播动画，直接收口
        if (intent.flags and Intent.FLAG_ACTIVITY_BROUGHT_TO_FRONT != 0) {
            finish()
            return
        }
        // U9 字体系统挂接点：只挂接上下文与资产源；正文（swap）/ 标题（阻塞）两角色子集改后台预载。
        // init 幂等：主线程取用先落系统兜底字体，后台加载完成后经状态流通知替换；
        // 缺失 / 超体积 / 损坏落成 Missing / Failed 可观测状态（带 reason），不上抛 UI，不阻断启动。
        runCatching { InkFontLoader.init(this) }
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        setContent {
            X40SplashScene(onFinish = ::enterMain)
        }
    }

    private fun enterMain() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}

/** 多图标入口占位：类名由 LauncherIconHelp 按 ComponentName 反射引用，不可改名 */
class Launcher1 : WelcomeActivity()
class Launcher2 : WelcomeActivity()
class Launcher3 : WelcomeActivity()
class Launcher4 : WelcomeActivity()
class Launcher5 : WelcomeActivity()
class Launcher6 : WelcomeActivity()