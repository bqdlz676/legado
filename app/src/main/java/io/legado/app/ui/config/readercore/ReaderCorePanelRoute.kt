package io.legado.app.ui.config.readercore

/**
 * 阅读核心面板路由清单（设置页「阅读」分组注册项 ↔ 面板宿主的稳定标识）。
 *
 * 每个枚举值对应一个经 core Host 收口的阅读域能力；面板本体在 [ReaderCorePanelHost]，
 * 注册行由 `b3ReaderCorePanelRows` 装配进 B3 设置页「阅读」分组。
 *
 * 口径：本枚举只持有稳定 id / 标题 / 摘要 / 搜索别名，不持副作用；点击动作由注册行
 * 的 onClick 回调经 `openPanel(route)` 上交设置页宿主挂面板。
 */
enum class ReaderCorePanelRoute(
    /** 稳定路由 id（注册点断言与面板分发共用，禁止改名 / 复用）。 */
    val id: String,
    /** 面板标题（设置行与面板头共用）。 */
    val title: String,
    /** 行摘要：当前 core 口径一句话说明。 */
    val summary: String,
    /** 搜索别名，供设置页搜索兜底命中。 */
    val keywords: List<String>,
) {
    /** 在读进度 + 阅读计时：core 章页位置 / 周入账统计面板。 */
    PROGRESS_AND_TIMER(
        id = "reader-core-progress-timer",
        title = "阅读进度与计时",
        summary = "章页位置、在读进度与累计阅读时长统计",
        keywords = listOf("progress", "timer", "进度", "计时", "时长", "reading"),
    ),

    /** 周账视图：自然周切片时长与 <30s 丢弃 / 4h 封顶命中计数，并排 app 区间累加口径。 */
    TIMER_WEEK_LEDGER(
        id = "reader-core-timer-week-ledger",
        title = "周账视图",
        summary = "自然周阅读时长切片；<30s 丢弃 / 4h 封顶命中计数，对照 app 区间累加口径",
        keywords = listOf("timer", "week", "ledger", "周账", "时长", "丢弃", "封顶", "reading"),
    ),

    /** 阅读进度台账：core 0 基章页位置与 app 1 基 / 末章 1f 换算对照，缺卷以 -1 占位。 */
    PROGRESS_LEDGER(
        id = "reader-core-progress-ledger",
        title = "阅读进度台账",
        summary = "0 基章页位置 ↔ app 1 基 / 末章读完 1f 换算对照；缺卷以 -1 占位",
        keywords = listOf("progress", "ledger", "台账", "进度", "章页", "换算", "占位"),
    ),

    /** 环比报表：上期 vs 本期 + Up / Down / Flat / None 趋势判定。 */
    STAT_REPORT(
        id = "reader-core-stat-report",
        title = "环比报表",
        summary = "上期 vs 本期环比；上升 / 下降 / 持平 / 不可比趋势判定",
        keywords = listOf("report", "trend", "环比", "报表", "上升", "下降", "持平", "不可比"),
    ),

    /** 页眉 / 页脚模板装配：槽位取舍与截断位统计面板。 */
    TEMPLATE_HEADER_FOOTER(
        id = "reader-core-template-header-footer",
        title = "页眉页脚模板",
        summary = "书名 / 章节 / 页码 / 进度槽位取舍与截断位",
        keywords = listOf("header", "footer", "页眉", "页脚", "模板", "tip"),
    ),

    /** 翻页守卫：翻页可行性与进度换算面板。 */
    PAGE_TURN(
        id = "reader-core-page-turn",
        title = "翻页守卫",
        summary = "翻页可行性拦截、全书 / 章内进度与剩余页",
        keywords = listOf("turn", "page", "翻页", "守卫", "进度"),
    ),

    /** 选词菜单：选中文段与动作项可用集面板。 */
    SELECTION_MENU(
        id = "reader-core-selection-menu",
        title = "选词菜单",
        summary = "选中文段、动作项可用集与端点交换 / 翻转记录",
        keywords = listOf("selection", "menu", "选词", "菜单", "高亮", "批注"),
    ),

    /** 文本变换：繁简 / 全半角 / 大小写变换面板。 */
    TEXT_TRANSFORM(
        id = "reader-core-text-transform",
        title = "文本变换",
        summary = "繁简 / 全半角 / 大小写变换与未命中保留记录",
        keywords = listOf("transform", "convert", "繁简", "变换", "转换", "简繁"),
    ),

    /** 字号分级 + 行距分行：字号档位、行高 / 段间距 / 每页行数面板。 */
    TYPOGRAPHY(
        id = "reader-core-typography",
        title = "字号与行距",
        summary = "字号分级、首行缩进、行高、段间距与每页行数",
        keywords = listOf("typography", "font", "lineheight", "字号", "行距", "分级"),
    );

    companion object {
        /** 按 id 反查路由；未知 id 返回 null（注册点断言与面板分发共用）。 */
        fun byId(id: String): ReaderCorePanelRoute? = entries.firstOrNull { it.id == id }
    }
}
