package io.legado.app.ui.config.backuptool.bridge

import io.legado.app.R
import io.legado.app.core.backup.model.BackupCategory
import io.legado.app.core.backup.restore.conflict.ConflictNote
import io.legado.app.core.backup.restore.conflict.PickSource
import io.legado.app.core.backup.restore.conflict.SideState
import io.legado.app.core.backup.restore.conflict.classifyConflict
import io.legado.app.data.appDb
import io.legado.app.data.entities.Book
import io.legado.app.ui.config.backuptool.state.BackupScopeGroup
import io.legado.app.ui.config.backuptool.state.PrecheckConflict
import io.legado.app.ui.config.backuptool.state.PrecheckResult
import io.legado.app.utils.GSON
import io.legado.app.utils.fromJsonArray
import io.legado.app.utils.compress.ZipUtils
import io.legado.app.utils.defaultSharedPreferences
import splitties.init.appCtx
import java.io.File

/**
 * 备份数据只读端口：面板 / 桥经此读 DAO 计数与备份包预检，不回写数据库与偏好。
 *
 * 构造缝可在测试替换：默认实现直连既有 appDb / 文件工具，属只读调用；任何读库 / 解析异常
 * 都在默认实现内收口成空预检或零计数，不把异常抛到 Compose 组合层。
 */
interface BackupDataPort {

    /** 五分组真实条目计数；读库失败各组回落 0。 */
    suspend fun scopeCounts(): Map<BackupScopeGroup, Int>

    /** 读取本地备份包：清单头 / 分组条目数 / 冲突项 / 缺失与损坏项；解析失败回落空预检。 */
    suspend fun inspectBackup(backupFile: File): PrecheckResult
}

/**
 * 默认只读端口实现：DAO 计数走既有 `appDb` 访问器；预检解压到临时目录后按既有 GSON 口径解析。
 *
 * 为什么临时目录用 cacheDir：预检只读取条目与计数，不留媒体 / 封面产物；用完即删，不污染
 * `Backup.backupPath` 暂存区（既有备份 / 恢复共用同一暂存目录，互不复用）。
 *
 * 文案口径：版本提示 / 字段人读名经 appCtx.getString 取资源（纯 JVM 端口不内联中文）。
 */
class AppBackupDataPort : BackupDataPort {

    override suspend fun scopeCounts(): Map<BackupScopeGroup, Int> = runCatching {
        mapOf(
            BackupScopeGroup.BOOKS to appDb.bookDao.all.size,
            BackupScopeGroup.SOURCES to appDb.bookSourceDao.all.size,
            BackupScopeGroup.PROGRESS to appDb.readRecordDao.all.size,
            BackupScopeGroup.CATEGORIES to appDb.bookGroupDao.all.size,
            BackupScopeGroup.SETTINGS to appCtx.defaultSharedPreferences.all.size,
        )
    }.getOrDefault(emptyMap())

    override suspend fun inspectBackup(backupFile: File): PrecheckResult {
        if (!backupFile.isFile) {
            return PrecheckResult(
                header = null,
                totalEntries = 0,
                byCategory = emptyMap(),
                conflicts = emptyList(),
                missing = emptyList(),
                corrupt = emptyList(),
                versionNote = appCtx.getString(R.string.backup_port_missing),
            )
        }
        val entries = runCatching { ZipUtils.getFilesPath(backupFile).orEmpty() }
            .getOrDefault(emptyList())
        val byCategory = LinkedHashMap<BackupCategory, Int>()
        val groupCounts = LinkedHashMap<BackupScopeGroup, Int>()
        BackupScopeGroup.entries.forEach { group ->
            val count = group.backupFiles.sumOf { fileName ->
                entries.count { it.substringAfterLast('/').equals(fileName, ignoreCase = true) }
            }
            groupCounts[group] = count
            byCategory[group.category] = (byCategory[group.category] ?: 0) + count
        }
        val conflicts = readConflicts(backupFile)
        return PrecheckResult(
            header = null,
            totalEntries = groupCounts.values.sum(),
            byCategory = byCategory,
            conflicts = conflicts,
            missing = emptyList(),
            corrupt = emptyList(),
            versionNote = appCtx.getString(R.string.backup_port_no_header),
        )
    }

    /** 比对书库条目与本地既有记录：一侧缺失记单侧缺失，双侧在场记双边均有更新待裁决。 */
    private fun readConflicts(backupFile: File): List<PrecheckConflict> {
        val staged = File(appCtx.cacheDir, "x76_precheck/${backupFile.name.hashCode()}")
        return runCatching {
            staged.deleteRecursively()
            ZipUtils.unZipToPath(backupFile, staged)
            val shelfFile = File(staged, "bookshelf.json")
            if (!shelfFile.isFile) return@runCatching emptyList()
            val remoteBooks = GSON.fromJsonArray<Book>(shelfFile.readText())
                .getOrElse { emptyList() }
            remoteBooks.mapNotNull { book ->
                val localPresent = runCatching { appDb.bookDao.has(book.bookUrl) }.getOrDefault(false)
                val kind = classifyConflict(
                    local = SideState(present = localPresent, changed = false, atMs = 0L),
                    remote = SideState(present = true, changed = false, atMs = 0L),
                )
                val winner = if (localPresent) PickSource.LOCAL else PickSource.REMOTE
                PrecheckConflict(
                    entity = book.bookUrl.ifBlank { book.origin },
                    kind = kind,
                    note = ConflictNote.forField(
                        book.name,
                        appCtx.getString(R.string.backup_port_record),
                        winner,
                        kind,
                    ),
                )
            }
        }.getOrDefault(emptyList()).also { staged.deleteRecursively() }
    }
}
