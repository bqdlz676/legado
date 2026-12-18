package io.legado.app.ui.map.guide

import android.content.Context

/**
 * Android 侧引导资源读取实现：从 assets 预设目录取脚本 JSON。
 *
 * 为什么单独文件：纯 JVM 状态机 / 单测不碰 Android 类型；本件只做 assets 读流与异常收口，
 * 读不出 / 文件缺失一律返回 null，由仓储落 [GuideResourceOutcome.Missing]（kill switch 不阻断进入）。
 */
class AssetGuideResourceSource(
    context: Context,
) : GuideResourceSource {

    private val assets = context.applicationContext.assets

    override fun readScriptJson(): String? {
        return try {
            assets.open(ASSET_PATH).bufferedReader().use { it.readText() }
        } catch (t: Throwable) {
            // 任何读流异常都按缺失收口：不遮地图、不抛到壳层。
            null
        }
    }

    private companion object {
        /** 引导脚本预设路径（相对 assets 根目录）。 */
        const val ASSET_PATH = "presets/guide/sandbox_guide.json"
    }
}
