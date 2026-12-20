package io.legado.app.ui.main.bookshelf

import android.content.Context
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import io.legado.app.constant.AppLog
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * S-10 · 书架减少动效闸（前倾 / 墨粉层统一收口在这一处判定）。
 *
 * 〔为什么放书架域〕壳层 `ShellPageSlot` 目前只把 reduceMotion 透传给设置页，书架 Fragment
 * 经 `ShelfFragmentHost` 内嵌、拿不到壳层布尔；本 helper 在书架组合内自读两路来源，
 * 不改壳层 / 其他页面文件。两路取或：
 *  - 系统无障碍「减少动画」：`ANIMATOR_DURATION_SCALE == 0f`，口径与 MainActivity.reduceMotion() 一致；
 *  - 皮肤动效档 [LocalSkin] 的 `motion.reduced`：皮肤显式声明静止时一并关闭。
 *
 * 〔低端机 / 兜底〕读系统设置抛异常（无 ContentResolver 的预览 / 单测环境）时回落 false，
 * 不抛异常、不静默把动效永久关掉；皮肤 reduced 为 true 时仍按关闭处理。
 */
@Composable
internal fun rememberShelfReduceMotion(): Boolean {
    val context = LocalContext.current
    // 系统档只在组合进入时读一次：与 MainActivity 口径一致，运行中切系统开关随重建生效。
    val systemReduced = remember(context) { readSystemReduceMotion(context) }
    val skinReduced = LocalSkin.current.motion.reduced
    return systemReduced || skinReduced
}

/** 纯函数式读取：动画时长尺度为 0 即系统减少动画；任何异常回落 false（宁可保留动效也不误关）。 */
private fun readSystemReduceMotion(context: Context): Boolean = try {
    Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f,
    ) == 0f
    // 兜底留痕：读取异常（无 ContentResolver 的预览/单测环境）仍按 false 回落，不吞掉堆栈。
} catch (e: Throwable) {
    AppLog.put("读系统减少动画设置失败，保留动效\n${e.localizedMessage}", e)
    false
}
