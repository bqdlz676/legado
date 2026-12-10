package io.legado.app.port

import io.legado.app.core.port.Font2Port
import io.legado.app.core.port.FontFallbackChain
import io.legado.app.core.port.FontHandle

/**
 * [Font2Port] 的唯一生产实现（占位骨架，待 R3 接线）。
 *
 * 现状回源（grep 命中行，供接线对照，本类当前不直调平台 Typeface 构造 API）：
 *  - 既有句柄构造缝（资产路径 → Typeface）：
 *    `app/src/main/java/io/legado/app/ui/font/InkFontLoader.kt:31`
 *    `Typeface.createFromAsset(assets, assetPath)`
 *  - 既有注册表解析入口：
 *    `app/src/main/java/io/legado/app/ui/font/InkFontLoader.kt:53`
 *    `val result = FontRegistry.resolve(role, src, handleLoader)`
 *  - 既有注册表签名：
 *    `app/src/main/java/io/legado/app/ui/font/FontRegistry.kt:25`
 *    `fun resolve(role: FontRole, source: FontAssetSource, loader: FontHandleLoader,): FontLoadResult {`
 *  - 既有视觉层回落分支（待上收到端口链）：
 *    `app/src/main/java/io/legado/app/ui/font/InkFontLoader.kt:98`
 *    `private fun fallbackTypeface(role: FontRole): Typeface = when (role.fallback) {`
 *  - 数字字体既有直调：
 *    `app/src/main/java/io/legado/app/ui/widget/BatteryView.kt:24`
 *    `Typeface.createFromAsset(context.assets, "font/number.ttf")`
 *  - 系统衬线既有直调：
 *    `app/src/main/java/io/legado/app/ui/widget/InkTimelineView.kt:45`
 *    `typeface = Typeface.SERIF`
 *
 * TODO(R3 接线)：把 [load] 桥到既有注册表解析与句柄构造缝；沿 [FontFallbackChain] 退到
 * 链尾兜底；取不到 / 超体积 / 损坏收敛为 `null`，回落句柄恒非空，不外抛。在核实可调用
 * 的既有 API 之前，本类不臆造平台方法名；当前实现用内存登记表收束。
 * core 侧消费方只依赖 [Font2Port] 接口，grep 不到本实现类名（R4）。
 */
class Font2PortAdapter : Font2Port {

    private val registry = LinkedHashMap<String, FontHandle>()

    /** 装配 / 测试注入已就位字体句柄；生产接线后由注册表回填，调用方不直接调本访问器。 */
    internal fun register(name: String, handle: FontHandle) {
        registry[name] = handle
    }

    override fun load(name: String): FontHandle? {
        if (name.isBlank()) return null
        return registry[name]
    }

    override fun fallback(): FontHandle =
        FontHandle(FontFallbackChain.SYSTEM_FALLBACK)
}
