package io.legado.app.help

import android.content.Context
import android.net.Uri
import io.legado.app.constant.AppConst
import io.legado.app.help.config.LocalConfig
import splitties.init.appCtx
import java.io.File
import java.security.MessageDigest
import java.util.zip.ZipFile

/**
 * 外置资源包管理器（patch132，方案 A；patch144 首启健壮性加固）。
 *
 * 资源包 = 一个带清单的 zip：根目录 `pack-manifest.json`，条目按 `books/` `map/` `people/`
 * 三棵树组织。APK 不再内置这三棵树；用户在设置页选包侧载，校验通过后解包到
 * `<filesDir>/external-assets/`，运行时经 [ExternalAssetResolver] 读取。
 *
 * 设计口径：
 * - 幂等：已存在且 size + sha256 一致的条目跳过，重复导入不重复写盘、不重复入库。
 * - 可校验：清单记录每条目 size + sha256Hex；解包后逐条复核，任一不符整包判失败。
 * - 版本口令：manifest.packVersion 与 [EXPECTED_PACK_VERSION] 比对；旧包提示更新。
 * - 失败可重试：包落在临时文件，校验失败不留半成品；用户可重新选包导入。
 */
object ExternalAssetsPack {

    /** 本版 App 配套的资源包版本号；资源包 manifest.packVersion 必须 ≥ 此值。 */
    const val EXPECTED_PACK_VERSION = 1L

    const val MANIFEST_NAME = "pack-manifest.json"
    const val PACK_NAME = "luowen-assets-pack"

    /** 资源包覆盖的数据域（与 build.gradle 摘出的三棵树一一对应）。 */
    val PACK_ROOTS = listOf("books", "map", "people")

    /** 导入结果：[imported] 本次新解包条数，[skipped] 幂等跳过条数，[version] 包版本。 */
    data class ImportResult(val imported: Int, val skipped: Int, val version: Long)

    /** 资源包状态（设置页空态文案与验收口径以此为准）。 */
    enum class State {
        /** 未导入：外置目录无记录、无条目。 */
        NOT_INSTALLED,

        /** 已导入且版本匹配。 */
        READY,

        /** 包版本过旧（或过新），提示更新导入。 */
        VERSION_MISMATCH,

        /** 有导入记录但目录 / 清单损坏，需要重新导入。 */
        CORRUPTED,
    }

    /**
     * 从用户选择的 Uri 导入资源包。
     *
     * @param progress 回调 `(已处理条数, 当前条目名)`，供进度提示；IO 线程内回调。
     * @throws IllegalArgumentException 清单缺失 / 域名越界 / 版本不匹配 / 校验失败时抛出，消息可直接上屏。
     */
    fun importPack(
        context: Context,
        uri: Uri,
        progress: (done: Int, entryName: String) -> Unit = { _, _ -> },
    ): ImportResult {
        val resolver = context.contentResolver
        val tmpFile = File(context.filesDir, "external-assets-pack.tmp")
        tmpFile.deleteOnExit()
        resolver.openInputStream(uri)?.use { input ->
            tmpFile.outputStream().use { output -> input.copyTo(output) }
        } ?: throw IllegalArgumentException("无法读取所选文件")

        val root = ExternalAssetResolver.externalRoot(context)
        var zip: ZipFile? = null
        return try {
            zip = ZipFile(tmpFile)
            val manifestEntry = zip.getEntry(MANIFEST_NAME)
                ?: throw IllegalArgumentException("资源包缺少 $MANIFEST_NAME 清单")
            val manifestJson = zip.getInputStream(manifestEntry).bufferedReader().use { it.readText() }
            val manifest = PackVerifier.parseManifest(manifestJson)
            PackVerifier.validateManifest(manifest, AppConst.appInfo.versionCode)

            var imported = 0
            var skipped = 0
            manifest.entries.forEachIndexed { index, entry ->
                PackVerifier.ensureSafePath(entry.path, manifest.roots)
                val zipEntry = zip.getEntry(entry.path)
                    ?: throw IllegalArgumentException("清单条目缺失：${entry.path}")
                val target = File(root, entry.path)
                val alreadyOk = target.isFile &&
                    target.length() == entry.size &&
                    PackVerifier.sha256Hex(target) == entry.sha256
                if (alreadyOk) {
                    skipped++
                } else {
                    target.parentFile?.mkdirs()
                    zip.getInputStream(zipEntry).use { input ->
                        target.outputStream().use { output -> input.copyTo(output) }
                    }
                    if (!PackVerifier.verifyEntry(entry, target)) {
                        target.delete()
                        throw IllegalArgumentException("校验失败：${entry.path}")
                    }
                    imported++
                }
                progress(index + 1, entry.path)
            }

            LocalConfig.assetPackVersion = manifest.packVersion
            LocalConfig.assetPackEntryCount = manifest.entries.size.toLong()
            LocalConfig.assetPackBuiltAt = manifest.builtAt
            ImportResult(imported, skipped, manifest.packVersion)
        } finally {
            runCatching { zip?.close() }
            tmpFile.delete()
        }
    }

    /** 当前资源包状态；纯读状态，不触发解压。 */
    fun state(context: Context): State {
        val root = ExternalAssetResolver.externalRoot(context)
        return deriveState(
            installedVersion = LocalConfig.assetPackVersion,
            entryCount = LocalConfig.assetPackEntryCount,
            rootDirExists = root.isDirectory,
        )
    }

    /**
     * 状态派生纯函数（patch144）：把持久化标志 / 盘上存在性映射到 [State]，不含 Android 依赖，
     * 宿主单测可直接喂入参覆盖全部分支。
     *
     * 口径与旧内联实现一致：无安装记录 → NOT_INSTALLED；有记录但目录缺失 / 条目数为 0 →
     * CORRUPTED；版本号不配套 → VERSION_MISMATCH；其余 READY。
     */
    internal fun deriveState(
        installedVersion: Long,
        entryCount: Long,
        rootDirExists: Boolean,
        expectedVersion: Long = EXPECTED_PACK_VERSION,
    ): State {
        if (installedVersion <= 0L) return State.NOT_INSTALLED
        if (!rootDirExists || entryCount <= 0L) return State.CORRUPTED
        if (installedVersion != expectedVersion) return State.VERSION_MISMATCH
        return State.READY
    }

    /** 便捷重载：使用全局 appCtx。 */
    fun importPack(uri: Uri, progress: (Int, String) -> Unit = { _, _ -> }): ImportResult =
        importPack(appCtx, uri, progress)
}

/**
 * 清单解析与校验的纯 JVM 部分：不依赖 Android Context，可直接在宿主单测里喂字符串 / 临时文件。
 */
object PackVerifier {

    data class PackEntry(
        val path: String,
        val sha256: String,
        val size: Long,
    )

    data class PackManifest(
        val packName: String,
        val packVersion: Long,
        val minAppVersionCode: Long,
        val roots: List<String>,
        val builtAt: String?,
        val entries: List<PackEntry>,
    )

    private val gson by lazy { com.google.gson.Gson() }

    fun parseManifest(json: String): PackManifest {
        val obj = gson.fromJson(json, Map::class.java)
            ?: throw IllegalArgumentException("清单不是合法 JSON")
        val packName = obj["packName"] as? String
            ?: throw IllegalArgumentException("清单缺 packName")
        val packVersion = (obj["packVersion"] as? Number)?.toLong()
            ?: throw IllegalArgumentException("清单缺 packVersion")
        val minAppVersionCode = (obj["minAppVersionCode"] as? Number)?.toLong() ?: 0L
        @Suppress("UNCHECKED_CAST")
        val roots = (obj["roots"] as? List<String>) ?: emptyList()
        val builtAt = obj["builtAt"] as? String
        @Suppress("UNCHECKED_CAST")
        val entriesRaw = obj["entries"] as? List<Map<String, Any?>>
            ?: throw IllegalArgumentException("清单缺 entries")
        val entries = entriesRaw.map { e ->
            val path = e["path"] as? String ?: throw IllegalArgumentException("条目缺 path")
            val sha256 = e["sha256"] as? String ?: throw IllegalArgumentException("条目缺 sha256")
            val size = (e["size"] as? Number)?.toLong()
                ?: throw IllegalArgumentException("条目缺 size")
            PackEntry(path, sha256.trim().lowercase(), size)
        }
        return PackManifest(packName, packVersion, minAppVersionCode, roots, builtAt, entries)
    }

    /** 清单级校验：包名匹配、版本非负、App 版本满足下限、条目非空。 */
    fun validateManifest(manifest: PackManifest, appVersionCode: Long) {
        if (manifest.packName != ExternalAssetsPack.PACK_NAME) {
            throw IllegalArgumentException("资源包包名不匹配：${manifest.packName}")
        }
        if (manifest.packVersion < 1L) {
            throw IllegalArgumentException("资源包版本号非法：${manifest.packVersion}")
        }
        if (manifest.minAppVersionCode > appVersionCode) {
            throw IllegalArgumentException("资源包要求 App 版本 ≥ ${manifest.minAppVersionCode}，当前 $appVersionCode")
        }
        if (manifest.entries.isEmpty()) {
            throw IllegalArgumentException("资源包清单为空")
        }
    }

    /** 路径安全：不允许 `..` 越界，且必须落在声明的 roots 之一内。 */
    fun ensureSafePath(path: String, roots: List<String>) {
        val normalized = path.replace("\\", "/")
        if (normalized.contains("..") || normalized.startsWith("/")) {
            throw IllegalArgumentException("非法资源路径：$path")
        }
        val ok = roots.any { normalized == it || normalized.startsWith("$it/") }
        if (!ok) {
            throw IllegalArgumentException("路径越出资源包域：$path")
        }
    }

    /** 复核条目：size 一致且 sha256 一致。 */
    fun verifyEntry(entry: PackEntry, file: File): Boolean {
        if (!file.isFile || file.length() != entry.size) return false
        return sha256Hex(file) == entry.sha256
    }

    fun sha256Hex(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }
}
