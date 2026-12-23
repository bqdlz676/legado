package io.legado.app.ui.main.storage

import io.legado.app.help.config.AppConfig
import io.legado.app.utils.FileDoc
import io.legado.app.utils.exists
import io.legado.app.utils.externalCache
import io.legado.app.utils.list
import io.legado.app.utils.externalFiles
import splitties.init.appCtx
import java.io.File

/**
 * 六类缓存的真实落盘根解析。
 *
 * 口径约定（每条都回 main 树既有实现，不在本件另造目录）：
 * - 纯 [File] 根取自 `appCtx` 的 `cacheDir / externalCacheDir / filesDir / externalFiles`；
 * - 音频缓存另有 SAF 树：用户所选 `AppConfig.audioCacheTreeUri` 下的 `LegadoAudioCache` 目录，
 *   文档句柄走既有 [FileDoc]，与 `AudioCacheManager` 的 `USER_CACHE_FOLDER` 同口径；
 * - 每个根都可能不存在（首启尚未生成），统计层按「目录不存在」边界收口，不臆造大小。
 *
 * 边界：`filesDir / externalFilesDir` 下未登记到任何一类的顶层件，本页既不计数也不清理，
 * 避免把书库副本、数据库等功能数据误算进「缓存」。
 */
internal object StoragePaths {

    private val cacheRoot: File get() = appCtx.cacheDir
    private val externalCacheRoot: File get() = appCtx.externalCache
    private val filesRoot: File get() = appCtx.filesDir
    private val externalFilesRoot: File get() = appCtx.externalFiles

    /** 数据包落盘根：与 core `PackLayout` 同一块 `filesDir/pack`。 */
    internal val packRoot: File get() = File(filesRoot, "pack")

    /** 外置资源解包根：与 `ExternalAssetResolver.externalRoot` 同口径。 */
    internal val externalAssetsRoot: File get() = File(filesRoot, "external-assets")

    /** 纯 File 根清单；SAF 音频根由 [audioDocRoot] 单独提供。 */
    fun plainRoots(bucket: StorageBucket): List<File> = when (bucket) {
        StorageBucket.SOURCE -> listOf(
            // CacheManager 落盘口：ACache 默认目录（cacheDir 侧）。
            File(cacheRoot, "ACache"),
            // BookSourceExtensions 探索缓存。
            File(cacheRoot, "explore"),
            // RssSourceExtensions 排序缓存。
            File(cacheRoot, "rssSortUrl"),
            // cacheDir=false 的 ACache 目录：规则导入快照 / 自动任务 / TTS 引擎规则。
            File(filesRoot, "ACache"),
        )

        StorageBucket.COVER -> listOf(
            // Glide InternalCacheDiskCacheFactory 默认磁盘目录名（未自定义目录）。
            File(cacheRoot, "image_manager_disk_cache"),
            // ReadRecordCoverCache.DIRECTORY = readRecordCovers（externalFiles 侧持久封面副本）。
            File(externalFilesRoot, "readRecordCovers"),
        )

        StorageBucket.CONTENT -> listOf(
            // BookHelp.cacheFolderName = book_cache：离线章节正文 / 漫画图片。
            File(externalFilesRoot, "book_cache"),
            // BookHelp.cacheEpubFolderName = epub：缓存解压电子书。
            File(externalFilesRoot, "epub"),
        )

        StorageBucket.AUDIO -> listOf(
            // ExoPlayerHelper SimpleCache 目录（externalCache 侧）。
            File(externalCacheRoot, "exoplayer"),
            // HttpReadAloudService TTS 分片目录。
            File(cacheRoot, "httpTTS"),
            // HttpReadAloudService SimpleCache 目录。
            File(cacheRoot, "httpTTS_cache"),
        )

        StorageBucket.PACK -> listOf(packRoot, externalAssetsRoot)

        StorageBucket.OTHER -> otherPlainRoots()
    }

    /** 「其它」显式登记的残余临时目录 / 文件；未识别顶层件不并入、不清理。 */
    private fun otherPlainRoots(): List<File> = listOf(
        // ReadBookConfig 阅读配置导出临时件。
        File(externalCacheRoot, "readConfig"),
        File(externalCacheRoot, "readConfig.zip"),
        // DirectLinkUpload 临时上传包。
        File(externalCacheRoot, "upload"),
        // CrashLogsDialog 崩溃日志目录。
        File(externalCacheRoot, "crash"),
        // ArchiveUtils 解压临时目录。
        File(externalCacheRoot, "ArchiveTemp"),
        // SharedJsScope 共享 JS 缓存目录。
        File(cacheRoot, "shareJs"),
        // Backup/LanBackup 局域网备份临时目录。
        File(cacheRoot, "lan_backup"),
        // FileAssociationViewModel 共享导入暂存目录。
        File(cacheRoot, "shared-books"),
        // CronetLoader so 下载临时件目录。
        File(cacheRoot, "so_download"),
        // BottomBarSkinManager 皮肤分享临时目录。
        File(cacheRoot, "bottomBarSkinShare"),
        // RealPathUtil 兼容临时目录。
        File(cacheRoot, "tmp"),
        // AppLogDialog 应用日志文件。
        File(cacheRoot, "applog.txt"),
    )

    /** 「其它」中按前缀匹配的 cacheDir 散件：BGM / 音效临时缓存。 */
    internal val otherPrefixFiles: List<String> = listOf("bgm_", "sfx_")

    /**
     * SAF 音频缓存根：用户所选树内的 [AUDIO_SAF_FOLDER] 目录。
     * 未选树 / 树不可用 / 目录不存在时返 null，统计层按「目录不存在」呈现。
     */
    fun audioDocRoot(): FileDoc? {
        val tree = AppConfig.audioCacheTreeUri?.takeIf { it.isNotBlank() } ?: return null
        return runCatching {
            val base = FileDoc.fromDir(tree)
            if (!base.exists()) return null
            base.list { it.isDir && it.name == AUDIO_SAF_FOLDER }?.firstOrNull()
        }.getOrNull()
    }

    /** 音频 SAF 子目录名，与 `AudioCacheManager.USER_CACHE_FOLDER` 同口径。 */
    const val AUDIO_SAF_FOLDER = "LegadoAudioCache"
}
