package io.legado.app.help.storage

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.net.toUri
import androidx.core.util.AtomicFile
import androidx.documentfile.provider.DocumentFile
import io.legado.app.R
import io.legado.app.constant.AppLog
import io.legado.app.constant.PreferKey
import io.legado.app.core.port.ClockPort
import io.legado.app.data.appDb
import io.legado.app.exception.NoStackTraceException
import io.legado.app.help.AppWebDav
import io.legado.app.help.DirectLinkUpload
import io.legado.app.help.SystemClockPort
import io.legado.app.help.config.AppConfig
import io.legado.app.help.config.LocalConfig
import io.legado.app.help.config.ReadBookConfig
import io.legado.app.help.config.ReplacePreviewConfig
import io.legado.app.help.config.ThemeConfig
import io.legado.app.help.coroutine.Coroutine
import io.legado.app.model.BookCover
import io.legado.app.utils.FileUtils
import io.legado.app.utils.GSON
import io.legado.app.utils.LogUtils
import io.legado.app.utils.compress.ZipUtils
import io.legado.app.utils.createFolderIfNotExist
import io.legado.app.utils.defaultSharedPreferences
import io.legado.app.utils.externalFiles
import io.legado.app.utils.getFile
import io.legado.app.utils.isContentScheme
import io.legado.app.utils.normalizeFileName
import io.legado.app.utils.openOutputStream
import io.legado.app.utils.outputStream
import io.legado.app.utils.writeToOutputStream
import kotlinx.coroutines.Dispatchers.IO
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import splitties.init.appCtx
import java.io.File
import java.io.FileInputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.TimeUnit
import io.legado.app.model.VideoPlay.VIDEO_PREF_NAME

internal fun selectedBackupFileNames(isEnabled: (String) -> Boolean): List<String> =
    buildList {
        if (isEnabled(BackupConfig.bookshelfContentKey)) {
            addAll(listOf("bookshelf.json", "bookGroup.json", "bookMemo.json"))
        }
        if (isEnabled(BackupConfig.annotationContentKey)) {
            addAll(listOf("bookmark.json", "highlight.json", "highlightRule.json"))
        }
        if (isEnabled(BackupConfig.sourceContentKey)) {
            addAll(listOf("bookSource.json", "rssSources.json", "rssStar.json", "sourceSub.json"))
        }
        if (isEnabled(BackupConfig.cookieContentKey)) {
            add(BackupConfig.cookieFileName)
        }
        if (isEnabled(BackupConfig.runtimeSourceCacheContentKey)) {
            add(BackupConfig.runtimeSourceCacheFileName)
        }
        if (isEnabled(BackupConfig.ruleContentKey)) {
            addAll(
                listOf(
                    "replaceRule.json",
                    "txtTocRule.json",
                    "httpTTS.json",
                    "keyboardAssists.json",
                    "dictRule.json",
                    "autoTask.json",
                    "servers.json",
                    DirectLinkUpload.ruleFileName,
                    BookCover.configFileName,
                )
            )
        }
        if (isEnabled(BackupConfig.historyContentKey)) {
            addAll(
                listOf(
                    "readRecord.json",
                    "searchHistory.json",
                    "readDailyRecords.json",
                )
            )
        }
        if (isEnabled(BackupConfig.settingContentKey)) {
            addAll(
                listOf(
                    ReadBookConfig.configFileName,
                    ReadBookConfig.shareConfigFileName,
                    ThemeConfig.configFileName,
                    "config.xml",
                    "videoConfig.xml",
                )
            )
        }
    }

internal val lanTransferIgnoredPrefKeys = setOf(
    PreferKey.remoteServerId,
    PreferKey.webDavUrl,
    PreferKey.webDavAccount,
    PreferKey.webDavPassword,
    PreferKey.webDavDir,
)

/**
 * 由 epoch 毫秒与设备名拼备份压缩包文件名（纯函数，便于固定时钟单测锁定日期段）。
 *
 * 时间敏感点：日期段来自传入的 [nowMillis]，不再直调系统时钟；设备名空 / 空白时
 * 退化为无设备名文件名。日期格式 `yyyy-MM-dd` 与 [normalizeFileName] 规范化口径
 * 与改造前逐字一致，默认时钟传入的仍是系统 epoch 毫秒。
 */
internal fun zipFileNameFor(nowMillis: Long, deviceName: String?): String {
    val backupDate = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        .format(Date(nowMillis))
    return if (deviceName?.isNotBlank() == true) {
        "backup${backupDate}-${deviceName}.zip"
    } else {
        "backup${backupDate}.zip"
    }.normalizeFileName()
}

/**
 * 自动备份间隔判定的纯函数部分（纯 JVM 可测，不碰偏好存储）。
 *
 * 口径：距上次备份 [lastBackup] 已超过 [intervalDays] 天则应备份；比较方向 `>=`、
 * 天→毫秒换算 [TimeUnit.DAYS] 与改造前一致。
 */
internal fun shouldBackupAt(now: Long, lastBackup: Long, intervalDays: Long): Boolean =
    now - lastBackup >= TimeUnit.DAYS.toMillis(intervalDays)

/**
 * 备份
 */
object Backup {

    val backupPath: String by lazy {
        appCtx.filesDir.getFile("backup").createFolderIfNotExist().absolutePath
    }
    val zipFilePath = "${appCtx.externalFiles.absolutePath}${File.separator}tmp_backup.zip"

    private const val TAG = "Backup"

    // 时间敏感点：备份文件名日期段、自动备份间隔判定、运行源缓存截止时刻、lastBackup 落写
    // 四处取时统一从本端口走；默认实现直走平台系统时钟，返回值与改造前逐毫秒等价。
    private val clock: ClockPort = SystemClockPort

    private fun getNowZipFileName(): String =
        zipFileNameFor(clock.nowMillis(), AppConfig.webDavDeviceName)

    internal fun shouldBackup(now: Long = clock.nowMillis()): Boolean =
        shouldBackupAt(now, LocalConfig.lastBackup, AppConfig.autoBackupIntervalDays.toLong())

    fun autoBack(context: Context) {
        if (!AppConfig.autoBackup || !shouldBackup()) return
        Coroutine.async {
            autoBackupLocked(context)
        }.onError {
            AppLog.put("自动备份失败\n${it.localizedMessage}")
        }
    }

    internal suspend fun autoBackupLocked(context: Context) {
        backupRestoreMutex.withLock {
            if (AppConfig.autoBackup && shouldBackup()) {
                withContext(IO) {
                    check(backup(context, AppConfig.backupPath, uploadWebDav = AppConfig.autoBackupWebDav)) {
                        "生成备份失败"
                    }
                }
            }
        }
    }

    suspend fun backupLocked(context: Context, path: String?, uploadWebDav: Boolean = true) {
        backupRestoreMutex.withLock {
            withContext(IO) {
                check(backup(context, path, uploadWebDav = uploadWebDav)) { "生成备份失败" }
            }
        }
    }

    suspend fun backupForLanTransferLocked(context: Context): File {
        return backupRestoreMutex.withLock {
            withContext(IO) {
                val directory = File(
                    context.cacheDir,
                    "lan_backup/send/${UUID.randomUUID()}",
                ).apply {
                    check(mkdirs() || isDirectory) { "无法创建传输目录" }
                }
                val workingZipFile = File(directory, "tmp_backup.zip")
                try {
                    backup(
                        context,
                        directory.absolutePath,
                        lanTransfer = true,
                        workingZipFile = workingZipFile,
                    )
                    directory.listFiles()
                        ?.singleOrNull { it.isFile && it.extension.equals("zip", true) }
                        ?: throw NoStackTraceException("生成局域网备份失败")
                } catch (error: Throwable) {
                    directory.deleteRecursively()
                    FileUtils.delete(backupPath)
                    throw error
                }
            }
        }
    }

    suspend fun backupBeforeLanRestoreLocked(context: Context) {
        backupRestoreMutex.withLock {
            withContext(IO) {
                check(
                    backup(
                        context,
                        AppConfig.backupPath,
                        uploadWebDav = false,
                        contentKeys = BackupConfig.contentKeys
                            .filterNotTo(hashSetOf()) {
                                it == BackupConfig.cookieContentKey ||
                                    it == BackupConfig.runtimeSourceCacheContentKey
                            },
                    )
                ) { "生成恢复前备份失败" }
            }
        }
    }

    private suspend fun backup(
        context: Context,
        path: String?,
        lanTransfer: Boolean = false,
        uploadWebDav: Boolean = !lanTransfer,
        contentKeys: Set<String>? = null,
        workingZipFile: File = File(zipFilePath),
    ): Boolean {
        LogUtils.d(TAG, "开始备份 path:$path")
        val enabledContentKeys = contentKeys?.toMutableSet()
            ?: BackupConfig.contentKeys.filterTo(hashSetOf()) {
                BackupConfig.contentIsEnabled(it)
            }
        if (lanTransfer) {
            enabledContentKeys.remove(BackupConfig.cookieContentKey)
            enabledContentKeys.remove(BackupConfig.runtimeSourceCacheContentKey)
        }
        val password = LocalConfig.password
        if (password.isNullOrBlank()) {
            when {
                BackupConfig.cookieContentKey in enabledContentKeys -> {
                    throw NoStackTraceException(
                        appCtx.getString(R.string.cookie_backup_password_required)
                    )
                }

                BackupConfig.runtimeSourceCacheContentKey in enabledContentKeys -> {
                    throw NoStackTraceException(
                        appCtx.getString(R.string.source_variables_backup_password_required)
                    )
                }
            }
        }
        val aes = BackupAES(password)
        FileUtils.delete(backupPath)
        val backupPersistedCovers = BackupConfig.persistedCoverContentKey in enabledContentKeys
        val backupOtherCovers = BackupConfig.otherCoverContentKey in enabledContentKeys
        val backupBackgrounds = BackupConfig.backgroundContentKey in enabledContentKeys
        val readConfigSnapshot = ReadBookConfig.configList.map { it.copy() }
        val shareReadConfigSnapshot = ReadBookConfig.shareConfig.copy()
        val backgroundPaths = if (backupBackgrounds) {
            arrayListOf<String>().apply {
                (readConfigSnapshot + shareReadConfigSnapshot).forEach { config ->
                    if (config.bgType == 2) add(config.bgStr)
                    if (config.bgTypeNight == 2) add(config.bgStrNight)
                    if (config.bgTypeEInk == 2) add(config.bgStrEInk)
                }
            }
        } else {
            emptyList()
        }
        val (books, memos) = appDb.runInTransaction(Callable {
            appDb.bookDao.all to appDb.bookMemoDao.all()
        })
        writeListToJson(
            books.map { book ->
                book.copy(
                    persistedCoverUrl = book.persistedCoverUrl
                        .takeIf { backupPersistedCovers },
                    variable = book.variable.takeUnless { lanTransfer },
                )
            },
            "bookshelf.json",
            backupPath,
        )
        writeListToJson(memos, "bookMemo.json", backupPath, writeEmpty = true)
        writeListToJson(appDb.bookmarkDao.all, "bookmark.json", backupPath)
        writeListToJson(appDb.bookHighlightDao.all, "highlight.json", backupPath)
        writeListToJson(
            appDb.highlightRuleDao.all,
            "highlightRule.json",
            backupPath,
            writeEmpty = true
        )
        writeListToJson(appDb.bookGroupDao.all, "bookGroup.json", backupPath)
        writeListToJson(appDb.bookSourceDao.all, "bookSource.json", backupPath)
        writeListToJson(appDb.rssSourceDao.all, "rssSources.json", backupPath)
        writeListToJson(appDb.rssStarDao.all, "rssStar.json", backupPath)
        writeListToJson(
            ReplacePreviewConfig.withSamples(appDb.replaceRuleDao.all),
            "replaceRule.json",
            backupPath
        )
        val includeReadRecordCovers = BackupConfig.readRecordCoverContentKey in enabledContentKeys &&
            BackupConfig.historyContentKey in enabledContentKeys
        writeListToJson(
            prepareReadRecordBackup(appDb.readRecordDao.all, appCtx.externalFiles, File(backupPath), includeReadRecordCovers),
            "readRecord.json", backupPath,
        )
        // 逐日明细（X117）：与阅读进度同组落包；漏备即用户数据丢失，宁可随组多备。
        writeListToJson(
            appDb.readDailyRecordDao.all(),
            "readDailyRecords.json", backupPath,
        )
        writeListToJson(appDb.searchKeywordDao.all, "searchHistory.json", backupPath)
        writeListToJson(appDb.ruleSubDao.all, "sourceSub.json", backupPath)
        writeListToJson(appDb.txtTocRuleDao.all, "txtTocRule.json", backupPath)
        writeListToJson(appDb.httpTTSDao.all, "httpTTS.json", backupPath)
        writeListToJson(appDb.keyboardAssistsDao.all, "keyboardAssists.json", backupPath)
        writeListToJson(appDb.dictRuleDao.all, "dictRule.json", backupPath)
        writeListToJson(appDb.autoTaskRuleDao.all(), "autoTask.json", backupPath)
        GSON.toJson(appDb.serverDao.all).let { json ->
            aes.runCatching {
                encryptBase64(json)
            }.getOrDefault(json).let {
                FileUtils.createFileIfNotExist(backupPath + File.separator + "servers.json")
                    .writeText(it)
            }
        }
        if (BackupConfig.cookieContentKey in enabledContentKeys) {
            val encryptedCookies = aes.encryptBase64(GSON.toJson(appDb.cookieDao.all))
            FileUtils.createFileIfNotExist(
                backupPath + File.separator + BackupConfig.cookieFileName
            ).writeText(encryptedCookies)
        }
        if (BackupConfig.runtimeSourceCacheContentKey in enabledContentKeys) {
            // 时间敏感点：运行源缓存只备份 deadline 尚未越过当前时刻的条目；截止基准走注入时钟。
            val runtimeCaches = appDb.cacheDao.getRuntimeSourceCaches(clock.nowMillis())
            val encryptedRuntimeCaches = aes.encryptBase64(GSON.toJson(runtimeCaches))
            FileUtils.createFileIfNotExist(
                backupPath + File.separator + BackupConfig.runtimeSourceCacheFileName
            ).writeText(encryptedRuntimeCaches)
        }
        currentCoroutineContext().ensureActive()
        GSON.toJson(readConfigSnapshot).let {
            FileUtils.createFileIfNotExist(backupPath + File.separator + ReadBookConfig.configFileName)
                .writeText(it)
        }
        GSON.toJson(shareReadConfigSnapshot).let {
            FileUtils.createFileIfNotExist(backupPath + File.separator + ReadBookConfig.shareConfigFileName)
                .writeText(it)
        }
        GSON.toJson(ThemeConfig.configList).let {
            FileUtils.createFileIfNotExist(backupPath + File.separator + ThemeConfig.configFileName)
                .writeText(it)
        }
        DirectLinkUpload.getConfig()?.takeUnless { lanTransfer }?.let {
            FileUtils.createFileIfNotExist(backupPath + File.separator + DirectLinkUpload.ruleFileName)
                .writeText(GSON.toJson(it))
        }
        BookCover.getConfig()?.let {
            FileUtils.createFileIfNotExist(backupPath + File.separator + BookCover.configFileName)
                .writeText(GSON.toJson(it))
        }
        currentCoroutineContext().ensureActive()
        val preferenceSnapshot = HashMap<String, Any?>(appCtx.defaultSharedPreferences.all)
        (preferenceSnapshot[PreferKey.coverFont] as? String)?.takeIf { it.isNotBlank() }?.let {
            if (!File(it).exists()) preferenceSnapshot[PreferKey.coverFont] = ""
        }
        writePreferenceSnapshot(appCtx, backupPath, "config") {
            putInt("readRecordSort", LocalConfig.getInt("readRecordSort", 0))
            preferenceSnapshot.forEach { (key, value) ->
                if (BackupConfig.keyIsNotIgnore(key) &&
                    (!lanTransfer || key !in lanTransferIgnoredPrefKeys)
                ) {
                    when (key) {
                        PreferKey.webDavPassword -> {
                            putString(key, aes.runCatching {
                                encryptBase64(value.toString())
                            }.getOrDefault(value.toString()))
                        }

                        else -> when (value) {
                            is Int -> putInt(key, value)
                            is Boolean -> putBoolean(key, value)
                            is Long -> putLong(key, value)
                            is Float -> putFloat(key, value)
                            is String -> putString(key, value)
                            is Set<*> -> {
                                @Suppress("UNCHECKED_CAST")
                                putStringSet(key, value as Set<String>)
                            }
                        }
                    }
                }
            }
        }
        currentCoroutineContext().ensureActive()
        writePreferenceSnapshot(appCtx, backupPath, "videoConfig") {
            appCtx.getSharedPreferences(VIDEO_PREF_NAME, Context.MODE_PRIVATE).all.forEach { (key, value) ->
                when (value) {
                    is Int -> putInt(key, value)
                    is Boolean -> putBoolean(key, value)
                    is Long -> putLong(key, value)
                    is Float -> putFloat(key, value)
                    is String -> putString(key, value)
                    is Set<*> -> {
                        @Suppress("UNCHECKED_CAST")
                        putStringSet(key, value as Set<String>)
                    }
                }
            }
        }
        currentCoroutineContext().ensureActive()
        val zipFileName = getNowZipFileName()
        val paths = ArrayList(selectedBackupFileNames(enabledContentKeys::contains))
        if (BackupConfig.settingContentKey in enabledContentKeys &&
            BackupConfig.keyIsNotIgnore(PreferKey.coverFont)
        ) {
            (preferenceSnapshot[PreferKey.coverFont] as? String)?.takeIf { it.isNotBlank() }?.let { fontPath ->
                val fontBackup = File(backupPath, BookCover.fontBackupFileName)
                val fontFile = File(fontPath)
                check(fontFile.isFile) { "Invalid cover font: $fontPath" }
                fontFile.copyTo(fontBackup, overwrite = true)
                paths.add(BookCover.fontBackupFileName)
            }
        }
        if (lanTransfer) {
            paths.removeAll(listOf("servers.json", DirectLinkUpload.ruleFileName))
        }
        for (i in 0 until paths.size) {
            paths[i] = backupPath + File.separator + paths[i]
        }
        paths.addAll(
            prepareBackupMediaDirectories(
                appCtx.externalFiles,
                File(backupPath),
                backgroundPaths,
                backupPersistedCovers,
                backupOtherCovers,
                backupBackgrounds,
            ).map { it.absolutePath }
        )
        FileUtils.delete(workingZipFile.absolutePath)
        if (includeReadRecordCovers) {
            File(backupPath, readRecordCoverDirectory).takeIf { it.isDirectory }?.let {
                paths.add(it.absolutePath)
            }
        }
        FileUtils.delete(workingZipFile.absolutePath.replace("tmp_", ""))
        val backupFileName = if (AppConfig.onlyLatestBackup) {
            "backup.zip"
        } else {
            zipFileName
        }
        try {
            if (!ZipUtils.zipFiles(paths, workingZipFile.absolutePath)) return false
            when {
                path.isNullOrBlank() -> {
                    copyBackup(workingZipFile, context.externalFiles, backupFileName)
                }

                path.isContentScheme() -> {
                    copyBackup(workingZipFile, context, path.toUri(), backupFileName)
                }

                else -> {
                    copyBackup(workingZipFile, File(path), backupFileName)
                }
            }
            if (uploadWebDav) {
                AppWebDav.backUpWebDav(zipFileName)
                if (backupBackgrounds) {
                    backgroundPaths.map {
                        if (it.contains(File.separator)) File(it) else appCtx.externalFiles.getFile("bg", it)
                    }.let { AppWebDav.upBgs(it.toTypedArray()) }
                }
            }
            currentCoroutineContext().ensureActive()
            // 时间敏感点：本地备份落写「上次备份时刻」，供自动备份间隔判定；取值走注入时钟。
            if (!lanTransfer) LocalConfig.lastBackup = clock.nowMillis()
            return true
        } finally {
            FileUtils.delete(backupPath)
            FileUtils.delete(workingZipFile.absolutePath)
        }
    }

    private suspend fun writeListToJson(
        list: List<Any>,
        fileName: String,
        path: String,
        writeEmpty: Boolean = false
    ) {
        currentCoroutineContext().ensureActive()
        withContext(IO) {
            if (list.isNotEmpty() || writeEmpty) {
                LogUtils.d(TAG, "阅读备份 $fileName 列表大小 ${list.size}")
                val file = FileUtils.createFileIfNotExist(path + File.separator + fileName)
                file.outputStream().buffered().use {
                    GSON.writeToOutputStream(it, list)
                }
                LogUtils.d(TAG, "阅读备份 $fileName 写入大小 ${file.length()}")
            } else {
                LogUtils.d(TAG, "阅读备份 $fileName 列表为空")
            }
        }
    }

    @Throws(Exception::class)
    @Suppress("SameParameterValue")
    private fun copyBackup(source: File, context: Context, uri: Uri, fileName: String) {
        val treeDoc = DocumentFile.fromTreeUri(context, uri)
            ?: throw NoStackTraceException("存储位置无效")
        // 先写同树临时条目，校验非零后再替换目标；失败只清临时件，旧备份保持不动。
        val pendingName = ".$fileName.pending"
        treeDoc.findFile(pendingName)?.delete()
        val pendingDoc = treeDoc.createFile("", pendingName)
            ?: throw NoStackTraceException("创建临时备份文件失败")
        try {
            val outputS = pendingDoc.openOutputStream()
                ?: throw NoStackTraceException("打开OutputStream失败")
            outputS.use {
                FileInputStream(source).use { inputS ->
                    inputS.copyTo(it)
                }
            }
            check(pendingDoc.length() > 0) { "备份包为空: $fileName" }
            val targetDoc = treeDoc.findFile(fileName)
            if (targetDoc == null) {
                DocumentsContract.renameDocument(
                    appCtx.contentResolver, pendingDoc.uri, fileName
                ) ?: throw NoStackTraceException("重命名临时备份文件失败")
            } else {
                // 旧目标存在：临时件拷到目标流；Provider 覆盖语义不一，真机回归同名覆盖路径。
                val targetOut = appCtx.contentResolver.openOutputStream(targetDoc.uri)
                    ?: throw NoStackTraceException("打开目标OutputStream失败")
                targetOut.use {
                    val pendingIn = appCtx.contentResolver.openInputStream(pendingDoc.uri)
                        ?: throw NoStackTraceException("打开临时备份InputStream失败")
                    pendingIn.use { it.copyTo(targetOut) }
                }
                treeDoc.findFile(pendingName)?.delete()
            }
        } catch (error: Throwable) {
            treeDoc.findFile(pendingName)?.delete()
            throw error
        }
    }

    @Throws(Exception::class)
    @Suppress("SameParameterValue")
    private fun copyBackup(source: File, rootFile: File, fileName: String) {
        val target = File(rootFile, fileName)
        // AtomicFile 先把旧件留作备份，流式写完校验非零再激活；失败回滚旧件，避免先删后写丢包。
        val atomicFile = AtomicFile(target)
        val targetOut = atomicFile.startWrite()
        try {
            FileInputStream(source).use { inputS ->
                inputS.copyTo(targetOut)
            }
            targetOut.flush()
            check(target.length() > 0) { "备份包为空: $fileName" }
            atomicFile.finishWrite(targetOut)
        } catch (error: Throwable) {
            atomicFile.failWrite(targetOut)
            throw error
        }
    }

    fun clearCache() {
        if (!backupRestoreMutex.tryLock()) return
        try {
            FileUtils.delete(backupPath)
            FileUtils.delete(zipFilePath)
            File(appCtx.cacheDir, "lan_backup").deleteRecursively()
        } finally {
            backupRestoreMutex.unlock()
        }
    }
}
