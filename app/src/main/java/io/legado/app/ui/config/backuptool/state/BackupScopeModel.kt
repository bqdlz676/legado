package io.legado.app.ui.config.backuptool.state

import androidx.annotation.StringRes
import io.legado.app.R
import io.legado.app.core.backup.model.BackupCategory
import splitties.init.appCtx

/**
 * 备份范围五分组（X76 二期）：书籍 / 书源 / 阅读进度 / 分类 / 设置。
 *
 * 为什么分组表收口在此：勾选态要同时对齐三件事——既有 BackupConfig 内容键、落包 JSON
 * 文件清单、DAO 只读描述；散落到面板会出现同一分组在按钮行与计划层各写一份别名。新增分组
 * 只改本表一处。口径回源：`help/storage/Backup.kt` 的 `selectedBackupFileNames` 与 `backup` 写侧清单。
 *
 * 人读标题走资源 id [labelRes]：枚举保持纯 JVM 不持 Context，组合层经 stringResource、
 * 纯逻辑桥经 appCtx.getString 解析，避免在枚举构造期碰 Android 上下文。
 */
enum class BackupScopeGroup(
    /** 稳定分组键：计划层与日志对账共用，禁止改名 / 复用。 */
    val key: String,
    /** 面板人读标题资源 id（组合层 / 桥解析，不在枚举内联中文）。 */
    @StringRes val labelRes: Int,
    /** 对齐既有 BackupConfig 内容键（写侧打包分组依据，与 Backup.kt 写侧逐字对齐）。 */
    val contentKey: String,
    /** 该组落包 JSON / 配置文件名清单。 */
    val backupFiles: List<String>,
    /** DAO 只读描述串：供面板与回执回源对账，本模型不在此直调 DAO。 */
    val daoDescriptor: String,
    /** core 备份条目类别：超限丢弃与恢复排序口径对齐 `core.backup.model`。 */
    val category: BackupCategory,
) {
    BOOKS(
        key = "books",
        labelRes = R.string.backup_group_books,
        contentKey = "backupBookshelf",
        backupFiles = listOf("bookshelf.json", "bookMemo.json"),
        daoDescriptor = "bookDao.all",
        category = BackupCategory.Books,
    ),
    SOURCES(
        key = "sources",
        labelRes = R.string.backup_group_sources,
        contentKey = "backupSources",
        backupFiles = listOf("bookSource.json", "rssSources.json", "rssStar.json", "sourceSub.json"),
        daoDescriptor = "bookSourceDao.all",
        category = BackupCategory.Sources,
    ),
    PROGRESS(
        key = "progress",
        labelRes = R.string.backup_group_progress,
        contentKey = "backupHistory",
        backupFiles = listOf("readRecord.json", "searchHistory.json"),
        daoDescriptor = "readRecordDao.all",
        category = BackupCategory.Progress,
    ),
    CATEGORIES(
        key = "categories",
        labelRes = R.string.backup_group_categories,
        contentKey = "backupBookshelf",
        backupFiles = listOf("bookGroup.json"),
        daoDescriptor = "bookGroupDao.all",
        category = BackupCategory.Other,
    ),
    SETTINGS(
        key = "settings",
        labelRes = R.string.backup_group_settings,
        contentKey = "backupSettings",
        backupFiles = listOf(
            "readConfig.json",
            "shareReadConfig.json",
            "themeConfig.json",
            "config.xml",
            "videoConfig.xml",
        ),
        daoDescriptor = "preferenceSnapshot",
        category = BackupCategory.Settings,
    );
}

/**
 * 勾选快照（不可变视图）：派生计划只按选中组枚举，不在此直读 DAO / 偏好。
 *
 * @param checked 分组 → 是否勾选；未登记的组按未勾选处理。
 */
data class ScopeSelection(
    val checked: Map<BackupScopeGroup, Boolean>,
) {
    /** 选中分组，按枚举序排列。 */
    val selectedGroups: List<BackupScopeGroup>
        get() = BackupScopeGroup.entries.filter { checked[it] == true }

    /** 选中组数，0..5。 */
    val selectedCount: Int get() = selectedGroups.size

    /** 可否发起导出：至少勾一组。 */
    val canStart: Boolean get() = selectedCount > 0

    /** 不可开始原因；可开始时为空串。 */
    val reason: String
        get() = if (canStart) "" else appCtx.getString(R.string.backup_selector_reason_empty)

    /** 对齐既有 BackupConfig 内容键去重集：写侧打包分组依据。 */
    fun selectedContentKeys(): Set<String> = selectedGroups.map { it.contentKey }.toSet()

    /** 选中组落包文件清单（按组序展平，供计划与回执对账）。 */
    fun selectedFiles(): List<String> = selectedGroups.flatMap { it.backupFiles }

    companion object {
        /**
         * 默认五组全勾：书架 / 进度 / 分类 / 设置属不可再生内容，书源可重新订阅；
         * 二期面板首屏不做默认裁剪，用户自行取消勾选。
         */
        val DEFAULT: ScopeSelection = ScopeSelection(
            BackupScopeGroup.entries.associateWith { true },
        )
    }
}
