package io.legado.app.ui.config.backuptool

/**
 * 备份同步与导入导出域「工具面板」路由清单（纯 JVM，不持副作用）。
 *
 * 三个入口各自对接一个 core Host，**不替换**既有备份打包 / WebDAV 同步 / 恢复流程：
 * - [SELECTOR] 对照 [io.legado.app.core.host.backupselect.BackupselectHost]：
 *   全选 / 反选只作用于可选项；单项切换未命中 NotFound、不可选项 Degraded；canStart 判定。
 * - [EXPORT_RANGE] 对照 [io.legado.app.core.host.exportrange.ExportrangeHost]：
 *   章节区间归一 + 勾选交集过滤，回告命中条数与首尾定位锚点。
 * - [IMPORT_QUEUE] 对照 [io.legado.app.core.host.importqueue.ImportQueueHost]：
 *   多任务排队、单运行槽抢占、收口身份校验与队列快照。
 *
 * 口径：本枚举只持有稳定 id / 标题 / 摘要 / 别名 / 对账 Host 名；点击动作由注册行
 * 的 onClick 回调上交设置页宿主挂起 [BackupToolPanelHost] 面板。
 */
enum class BackupToolRoute(
    /** 稳定路由 id（注册点断言与面板分发共用，禁止改名 / 复用）。 */
    val id: String,
    /** 面板标题（设置行与面板头共用）。 */
    val title: String,
    /** 行摘要：当前 core 口径一句话说明。 */
    val summary: String,
    /** 对应 core Host 类名，供空态 / 日志对账。 */
    val host: String,
    /** 搜索别名，供设置页搜索兜底命中。 */
    val keywords: List<String>,
) {
    /** 备份项选择器：全选 / 反选 / 单项切换、可选项门控与可否开始判定（core `BackupselectHost`）。 */
    SELECTOR(
        id = "backup-tool-selector",
        title = "备份项选择",
        summary = "全选 / 反选 / 单项切换；可选项门控与可否开始判定",
        host = "BackupselectHost",
        keywords = listOf("backup", "selector", "select", "选择", "备份项", "勾选", "全选"),
    ),

    /** 导出范围过滤：章节区间 + 勾选交集，回告命中条数与排序首尾定位（core `ExportrangeHost`）。 */
    EXPORT_RANGE(
        id = "backup-tool-export-range",
        title = "导出范围过滤",
        summary = "按章节区间与勾选交集过滤，回告命中条数与首尾定位",
        host = "ExportrangeHost",
        keywords = listOf("export", "range", "filter", "导出", "范围", "过滤", "章节", "划线"),
    ),

    /** 导入队列槽位：多任务排队、单运行槽抢占与收口身份校验（core `ImportQueueHost`）。 */
    IMPORT_QUEUE(
        id = "backup-tool-import-queue",
        title = "导入队列槽位",
        summary = "多任务排队、单运行槽抢占与收口身份校验",
        host = "ImportQueueHost",
        keywords = listOf("import", "queue", "slot", "导入", "队列", "槽位", "抢占", "排队"),
    );

    companion object {
        /** 按 id 反查路由；未知 / 空白 id 返回 null（注册点断言与面板分发共用）。 */
        fun byId(id: String?): BackupToolRoute? =
            entries.firstOrNull { it.id == id?.trim() }
    }
}
