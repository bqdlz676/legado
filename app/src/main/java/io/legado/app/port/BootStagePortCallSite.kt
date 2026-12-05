package io.legado.app.port

/**
 * [io.legado.app.core.port.BootStagePort] 待改造调用点登记册（FU-207）。
 *
 * 口径（R3）：本件只登记「当前启动流程直调平台句柄 / 内联阶段判断、日后应改走端口」的
 * 位置，本轮不迁移任何既有文件；`before` 为现状写法，`after` 为目标端口写法，供后续接线
 * 对照。登记条目均来自仓内真实 grep 命中行，不虚构文件或行号。
 */
object BootStagePortCallSite {

    /** 一条待改造点：[file] 相对路径，[line] 现状行号，[before] 现状写法，[after] 目标写法。 */
    data class Entry(
        val file: String,
        val line: Int,
        val before: String,
        val after: String,
    )

    /** 全部待改造点；新增点追加到表尾，不删除历史登记。 */
    val entries: List<Entry> = listOf(
        Entry(
            file = "app/src/main/java/io/legado/app/ui/welcome/WelcomeActivity.kt",
            line = 36,
            before = "runCatching { InkFontLoader.init(this) }",
            after = "// 字体预载步改走 bootStagePort.advance(FONT_PRELOAD, succeeded)，失败收敛 DEGRADED",
        ),
        Entry(
            file = "app/src/main/java/io/legado/app/ui/welcome/WelcomeActivity.kt",
            line = 44,
            before = "SplashScene(onFinish = ::enterMain)",
            after = "// 动画步收口改走 bootStagePort.advance(SPLASH_ANIM, succeeded)，阶段推进由端口登记",
        ),
        Entry(
            file = "app/src/main/java/io/legado/app/ui/welcome/WelcomeActivity.kt",
            line = 48,
            before = "private fun enterMain() {",
            after = "// 进入主壳前核对 currentStage()；DEGRADED 仍允许进入，不卡启动页",
        ),
        Entry(
            file = "app/src/main/java/io/legado/app/App.kt",
            line = 124,
            before = "launch { runCatching { io.legado.app.help.chrono.Chronology.ensureLoaded(appCtx) } }",
            after = "// 后台自检步改走 bootStagePort.advance(SELF_CHECK, succeeded)，失败不阻塞启动",
        ),
    )
}
