package io.legado.app.ui.config.readaloud

/**
 * 朗读面板路由清单（B3 设置页「阅读 → 朗读」注册项 ↔ 面板宿主的稳定标识）。
 *
 * 每个枚举值对应一个经 core Host 收口的朗读域能力；面板本体在 [ReadAloudPanelHost]，
 * 注册行由 `b3ReadAloudPanelRows` 装配进 B3 设置页「阅读」分组。
 *
 * 口径：本枚举只持有稳定 id / 标题 / 摘要 / 搜索别名，不持副作用；点击动作由注册行
 * 的 onClick 回调经 `openReadAloud(route)` 上交设置页宿主挂面板。
 */
enum class ReadAloudPanelRoute(
    /** 稳定路由 id（注册点断言与面板分发共用，禁止改名 / 复用）。 */
    val id: String,
    /** 面板标题（设置行与面板头共用）。 */
    val title: String,
    /** 行摘要：当前 core 口径一句话说明。 */
    val summary: String,
    /** 搜索别名，供设置页搜索兜底命中。 */
    val keywords: List<String>,
) {
    /** 章节切分：按总时长均分章节切片，余数前置补齐。 */
    AUDIOCHAPTER(
        id = "read-aloud-audio-chapter",
        title = "章节切分",
        summary = "按总时长均分章节切片，余数前置补齐",
        keywords = listOf("chapter", "split", "audiochapter", "章节", "切分", "朗读"),
    ),

    /** 朗读浮条：播放段落、进度与闪避状态对照。 */
    AUDIOBAR(
        id = "read-aloud-audio-bar",
        title = "朗读浮条",
        summary = "播放段落、进度与闪避状态对照",
        keywords = listOf("bar", "stage", "audio bar", "浮条", "进度", "闪避", "朗读"),
    ),

    /** 语速档位：档位线性映射引擎倍率，越界夹紧。 */
    TTSRATE(
        id = "read-aloud-tts-rate",
        title = "语速档位",
        summary = "档位线性映射引擎倍率，越界夹紧",
        keywords = listOf("rate", "speed", "tts rate", "语速", "档位", "倍率", "朗读"),
    ),

    /** 朗读定位：点按段落 / 句下标跳转，越界回退最近位置。 */
    TTSSEEK(
        id = "read-aloud-tts-seek",
        title = "朗读定位",
        summary = "点按段落 / 句下标跳转，越界回退最近位置",
        keywords = listOf("seek", "offset", "tts seek", "定位", "跳转", "句", "段落", "朗读"),
    );

    companion object {
        /** 按 id 反查路由；未知 id 返回 null（注册点断言与面板分发共用）。 */
        fun byId(id: String): ReadAloudPanelRoute? = entries.firstOrNull { it.id == id }
    }
}
