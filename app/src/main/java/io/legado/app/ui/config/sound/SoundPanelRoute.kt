package io.legado.app.ui.config.sound

/**
 * 音效面板路由清单（设置页注册行 ↔ 面板宿主的稳定标识）。
 *
 * 口径同其他域面板路由：枚举只持稳定 id / 标题 / 摘要 / 搜索别名，不持副作用；
 * 点击动作由注册行 onClick 上交设置页宿主挂起 [SoundPanelHost]。
 */
enum class SoundPanelRoute(
    /** 稳定路由 id（注册点断言与面板分发共用，禁止改名 / 复用）。 */
    val id: String,
    /** 面板标题（设置行与面板头共用）。 */
    val title: String,
    /** 行摘要：面板内容一句话说明。 */
    val summary: String,
    /** 搜索别名，供设置页搜索兜底命中。 */
    val keywords: List<String>,
) {

    /** 音效反馈：三态镜像、逐条开关 / 试听、缺失资产清单。 */
    SOUND_SETTINGS(
        id = "sound-settings",
        title = "音效反馈",
        summary = "全 App 交互音效：三态开关、逐条试听与缺失资产",
        keywords = listOf("sound", "音效", "声音", "InkSoundPool"),
    );

    companion object {
        /** 按 id 反查路由；未知 id 返回 null（注册点断言与面板分发共用）。 */
        fun byId(id: String): SoundPanelRoute? = entries.firstOrNull { it.id == id }
    }
}
