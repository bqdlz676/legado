package io.legado.app.ui.map.guide

/**
 * 引导资源读取抽象（纯 JVM 可注入字符串；Android 侧实现见 [AssetGuideResourceSource]）。
 *
 * 为什么单独抽口：资源加载在状态机与 UI 之外，单测可喂内存串，Android 侧读 assets，
 * 两条路径共用同一解析与兜底口径。
 */
interface GuideResourceSource {

    /** 读回脚本 JSON 串；null = 资源缺失 / 读不出。 */
    fun readScriptJson(): String?
}

/**
 * 引导资源仓储：读源 + 解析收口，对外只给 [GuideResourceOutcome]。
 *
 * 不持 Android 类型；构造注入源，单测可用内存 fake。读取抛异常按缺失收口，
 * 不让资源层故障阻断进入地图。
 */
class GuideRepository(
    private val source: GuideResourceSource,
) {

    /** 加载并解析引导脚本；任何失败都落显式枚举，不抛异常。 */
    fun load(): GuideResourceOutcome {
        val raw = try {
            source.readScriptJson()
        } catch (t: Throwable) {
            return GuideResourceOutcome.Missing
        }
        return GuideScriptParser.parse(raw)
    }
}
