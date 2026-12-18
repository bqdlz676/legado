package io.legado.app.core.browser

/**
 * NAV-WEBVIEW-01 书源/帮助 WebView 紧凑菜单模型（落文3.0 总规格 v3 §6.6）。
 *
 * 纯 JVM 内核：不持有任何 Android 运行时，菜单条目由接入层贴到自绘菜单上；
 * 本文件只负责「哪些条目在什么场景可用、条目字段是什么」，不做渲染。
 *
 * 五项紧凑菜单（和平精英参照：menu_readmode / menu_saveflow / fitscreen / fav / copylink）：
 * 1. 阅读模式（menu_readmode）——书源页正文排版切换；
 * 2. 省流（menu_saveflow）——图片/脚本精简加载；
 * 3. 适应屏幕（fitscreen）——按屏宽缩放排版；
 * 4. 收藏页面（fav）——把当前书源/帮助页加入收藏；
 * 5. 复制链接（copylink）——复制当前页面地址。
 */

/** WebView 场景：仅书源、帮助两类豁免场景开 WebView；其余由接入层拒收。 */
enum class WebMenuScene(val key: String) {
    /** 书源页：五项菜单全量可用。 */
    SOURCE("source"),

    /** 帮助页：只保留与阅读无关的通用项（适应屏幕 / 复制链接）。 */
    HELP("help");

    companion object {
        /** 按键名回落解析；空串/未知键返回 null，交由模型走最小菜单兜底。 */
        fun fromKey(key: String?): WebMenuScene? {
            if (key.isNullOrBlank()) return null
            return entries.firstOrNull { it.key == key.trim().lowercase() }
        }
    }
}

/**
 * 单条紧凑菜单。
 *
 * @param id 稳定条目 id（与参照键同名，便于埋点与测试回源）；
 * @param title 展示标题，接入层贴到菜单文案位；
 * @param enabled 是否可用（禁用态置灰，不参与点击动作）；
 * @param active 是否处于选中态（如阅读模式已开、已收藏）；
 * @param actionKey 动作键，接入层据此分发点击动作；模型不解释动作语义。
 */
data class WebMenuItem(
    val id: String,
    val title: String,
    val enabled: Boolean,
    val active: Boolean,
    val actionKey: String,
)

/** 紧凑菜单装配器：按场景过滤可用项，未知场景回落最小菜单，保证菜单不空白。 */
object CompactWebMenuModel {

    /** 阅读模式条目。 */
    val READMODE = WebMenuItem(
        id = "menu_readmode",
        title = "阅读模式",
        enabled = true,
        active = false,
        actionKey = "web_menu.readmode",
    )

    /** 省流条目。 */
    val SAVEFLOW = WebMenuItem(
        id = "menu_saveflow",
        title = "省流",
        enabled = true,
        active = false,
        actionKey = "web_menu.saveflow",
    )

    /** 适应屏幕条目。 */
    val FITSCREEN = WebMenuItem(
        id = "fitscreen",
        title = "适应屏幕",
        enabled = true,
        active = false,
        actionKey = "web_menu.fitscreen",
    )

    /** 收藏页面条目。 */
    val FAV = WebMenuItem(
        id = "fav",
        title = "收藏页面",
        enabled = true,
        active = false,
        actionKey = "web_menu.fav",
    )

    /** 复制链接条目。 */
    val COPYLINK = WebMenuItem(
        id = "copylink",
        title = "复制链接",
        enabled = true,
        active = false,
        actionKey = "web_menu.copylink",
    )

    /** 书源页全量五项。 */
    private val sourceMenu = listOf(READMODE, SAVEFLOW, FITSCREEN, FAV, COPYLINK)

    /** 帮助页子集：帮助页不需要阅读模式/省流/收藏，只留通用两项。 */
    private val helpMenu = listOf(FITSCREEN, COPYLINK)

    /** 未知场景最小菜单：仅复制链接，保证任何场景下菜单至少有一个可行动项。 */
    private val minimalMenu = listOf(COPYLINK)

    /** 按枚举场景取菜单；null 场景回落最小菜单。 */
    fun itemsFor(scene: WebMenuScene?): List<WebMenuItem> = when (scene) {
        WebMenuScene.SOURCE -> sourceMenu
        WebMenuScene.HELP -> helpMenu
        null -> minimalMenu
    }

    /** 按键名取菜单；空串/未知键回落最小菜单（不抛异常、不返回空列表）。 */
    fun itemsFor(sceneKey: String?): List<WebMenuItem> = itemsFor(WebMenuScene.fromKey(sceneKey))

    /** 切换指定条目的选中态；未命中 id 时原样返回列表（未知动作不崩）。 */
    fun toggleActive(items: List<WebMenuItem>, itemId: String): List<WebMenuItem> =
        items.map { if (it.id == itemId) it.copy(active = !it.active) else it }
}
