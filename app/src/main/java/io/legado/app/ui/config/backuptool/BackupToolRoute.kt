package io.legado.app.ui.config.backuptool

/**
 * 备份同步与导入导出域「工具面板」路由清单（纯 JVM，不持副作用）。
 *
 * 三个入口各自对接一个 core Host，**不替换**既有备份打包 / WebDAV 同步 / 恢复流程：
 * - [SELECTOR] 对照 [io.legado.app.core.host.backupselect.BackupselectHost]：
 *   二期落点为五分组范围勾选（书籍 / 书源 / 阅读进度 / 分类 / 设置），勾选集合产出导出计划切片。
 * - [EXPORT_RANGE] 对照 [io.legado.app.core.host.exportrange.ExportrangeHost]：
 *   二期落点为逐组导出进度与完成回显（文件名 / 体积 / 条目数）。
 * - [IMPORT_QUEUE] 对照 [io.legado.app.core.host.importqueue.ImportQueueHost]：
 *   二期落点为导入预检（清单头 / 条目数 / 冲突项）、三选决策与失败回滚兜底。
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
    /** 范围选择：五分组勾选，按勾选切片导出计划（core `BackupselectHost` 门控口径）。 */
    SELECTOR(
        id = "backup-tool-selector",
        title = "备份范围选择",
        summary = "书籍 / 书源 / 进度 / 分类 / 设置分组勾选，按勾选切片导出计划",
        host = "BackupselectHost",
        keywords = listOf("backup", "selector", "select", "选择", "备份项", "勾选", "全选", "范围", "分组"),
    ),

    /** 导出进度与结果：逐组进度，完成回显文件名 / 体积 / 条目数（core `ExportrangeHost` 口径）。 */
    EXPORT_RANGE(
        id = "backup-tool-export-range",
        title = "导出进度与结果",
        summary = "逐组导出进度，完成回显文件名、体积与条目数",
        host = "ExportrangeHost",
        keywords = listOf("export", "range", "progress", "导出", "进度", "结果", "体积", "条目"),
    ),

    /** 导入预检与兜底：清单头 / 条目数 / 冲突项，三选决策与失败回滚（core `ImportQueueHost` 口径）。 */
    IMPORT_QUEUE(
        id = "backup-tool-import-queue",
        title = "导入预检与兜底",
        summary = "预检包内条目与冲突，覆盖 / 跳过 / 取消三选；中断回滚兜底",
        host = "ImportQueueHost",
        keywords = listOf("import", "queue", "precheck", "导入", "预检", "冲突", "覆盖", "跳过", "取消", "回滚"),
    );

    companion object {
        /** 按 id 反查路由；未知 / 空白 id 返回 null（注册点断言与面板分发共用）。 */
        fun byId(id: String?): BackupToolRoute? =
            entries.firstOrNull { it.id == id?.trim() }
    }
}
