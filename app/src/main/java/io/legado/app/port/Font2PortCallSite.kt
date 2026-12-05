package io.legado.app.port

/**
 * [io.legado.app.core.port.Font2Port] 待改造调用点登记册（FU-222）。
 *
 * 口径（R3）：本件只登记「当前直调平台 Typeface 构造 / 在视觉层各自回落、日后应改走端口」
 * 的位置，本轮不迁移任何既有文件。登记条目均来自仓内真实 grep 命中行，不虚构文件或行号。
 */
object Font2PortCallSite {

    /** 全部待改造点；条目格式：`相对路径:行 现状写法 — 说明`；新增点追加到表尾。 */
    val sites: List<String> = listOf(
        "app/src/main/java/io/legado/app/ui/font/InkFontLoader.kt:31 Typeface.createFromAsset(assets, assetPath) — 句柄构造改由 Font2Port.load 产出",
        "app/src/main/java/io/legado/app/ui/font/InkFontLoader.kt:53 FontRegistry.resolve(role, src, handleLoader) — 解析结果改由端口承接，调用方只认 FontHandle",
        "app/src/main/java/io/legado/app/ui/font/FontRegistry.kt:25 fun resolve(role, source, loader): FontLoadResult — 注册表为既有上游件，端口桥接不重写其判型逻辑",
        "app/src/main/java/io/legado/app/ui/font/InkFontLoader.kt:98 private fun fallbackTypeface(role) = when (role.fallback) — 回落分支上收到 FontFallbackChain，调用方不再各自 try-catch",
        "app/src/main/java/io/legado/app/ui/widget/BatteryView.kt:24 Typeface.createFromAsset(context.assets, \"font/number.ttf\") — 数字字体直调，改走 load(\"number-tabular\")，缺失走 fallback()",
        "app/src/main/java/io/legado/app/ui/widget/InkTimelineView.kt:45 typeface = Typeface.SERIF — 系统衬线直调，改走 fallback() 兜底句柄",
    )
}
