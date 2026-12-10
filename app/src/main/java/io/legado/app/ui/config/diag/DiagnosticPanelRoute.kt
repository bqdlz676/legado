package io.legado.app.ui.config.diag

/**
 * 诊断面板路由清单（设置页注册项 ↔ 诊断面板宿主的稳定标识）。
 *
 * 两个入口各覆盖判定表一个域：
 *  - [NETWORK_FETCH_DIAG]：网络与抓取域 4 个 prefetch Host；
 *  - [TOOLS_DIAG]：基础与工具件域 6 个工具件 Host。
 *
 * 口径：本枚举只持有稳定 id / 标题 / 摘要 / 搜索别名，不持副作用；点击动作由注册行
 * 的 onClick 回调经 `openDiagPanel(route)` 上交设置页宿主挂面板。
 */
enum class DiagnosticPanelRoute(
    /** 稳定路由 id（注册点断言与面板分发共用，禁止改名 / 复用）。 */
    val id: String,
    /** 面板标题（设置行与面板头共用）。 */
    val title: String,
    /** 行摘要：当前 core 口径一句话说明。 */
    val summary: String,
    /** 搜索别名，供设置页搜索兜底命中。 */
    val keywords: List<String>,
) {
    /** 网络与抓取诊断：预取空态 / 预算分配 / 收益估算 / 章节窗口。 */
    NETWORK_FETCH_DIAG(
        id = "diag-network-fetch",
        title = "抓取与网络诊断",
        summary = "预取空态、预算分配、收益估算与章节窗口四个 Host 的状态与统计",
        keywords = listOf("fetch", "network", "prefetch", "预取", "网络", "抓取", "诊断", "窗口", "预算"),
    ),

    /** 基础与工具件诊断：线装 / 锁线 / 度量 / 籽格 / 楼层 / 音量三态。 */
    TOOLS_DIAG(
        id = "diag-tools",
        title = "基础与工具件诊断",
        summary = "线装、锁线、多边形度量、籽格排布、楼层还原与音量三态六个 Host 的状态与边界判定",
        keywords = listOf("tools", "binding", "volume", "thread", "工具", "基础", "诊断", "装订", "楼层"),
    );

    companion object {
        /** 按 id 反查路由；未知 id 返回 null（注册点断言与面板分发共用）。 */
        fun byId(id: String): DiagnosticPanelRoute? = entries.firstOrNull { it.id == id }
    }
}
