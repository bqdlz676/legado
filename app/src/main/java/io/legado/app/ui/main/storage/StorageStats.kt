package io.legado.app.ui.main.storage

import io.legado.app.utils.FileDoc
import io.legado.app.utils.exists
import io.legado.app.utils.externalFiles
import io.legado.app.utils.list
import splitties.init.appCtx
import java.io.File

/**
 * 单类缓存的实测快照。
 *
 * @property bytes 真实目录遍历求和的字节数；取不到为 0。
 * @property fileCount 遍历到的文件件数（目录不计）。
 * @property exists 至少有一个落盘根真实存在；false 即「目录尚未创建」边界。
 * @property error 遍历收口到的首个异常文案；null 表示本次读取无异常。
 * @property paths 可读的已落盘根路径清单（File 绝对路径 / SAF 树 URI）。
 */
internal data class BucketStat(
    val bucket: StorageBucket,
    val bytes: Long,
    val fileCount: Int,
    val exists: Boolean,
    val error: String? = null,
    val paths: List<String> = emptyList(),
)

/**
 * 整页快照。
 *
 * @property buckets 六类实测结果，顺序与 [StorageBucket] 一致。
 * @property totalBytes 六类字节求和（非各类展示值的二次估算）。
 * @property freeBytes 磁盘剩余字节；取不到为 -1，页面按「不可读取」呈现。
 * @property error 整表遍历级异常；null 表示快照装配成功。
 */
internal data class StorageSnapshot(
    val buckets: List<BucketStat>,
    val totalBytes: Long,
    val freeBytes: Long,
    val error: String? = null,
)

private class WalkAccumulator(
    var bytes: Long = 0L,
    var count: Int = 0,
)

/** 目录遍历求和：纯 File 树递归累加文件长度；异常逐子树收口，不穿透崩页。 */
internal object StorageStats {

    fun snapshot(): StorageSnapshot {
        val buckets = StorageBucket.entries.map { stat(it) }
        val total = buckets.sumOf { it.bytes.coerceAtLeast(0L) }
        val free = runCatching {
            appCtx.filesDir.usableSpace.takeIf { it >= 0L } ?: appCtx.externalFiles.usableSpace
        }.getOrDefault(-1L)
        return StorageSnapshot(buckets = buckets, totalBytes = total, freeBytes = free)
    }

    /** 单类字节量复算：清理前后两次读数相减得真实释放字节，不复用内存估算。 */
    fun bucketBytes(bucket: StorageBucket): Long = stat(bucket).bytes.coerceAtLeast(0L)

    private fun stat(bucket: StorageBucket): BucketStat {
        val acc = WalkAccumulator()
        var exists = false
        val errors = mutableListOf<String>()
        val paths = mutableListOf<String>()

        StoragePaths.plainRoots(bucket).forEach { root ->
            val outcome = walkPlain(root, acc)
            if (outcome.exists) {
                exists = true
                paths.add(root.absolutePath)
                outcome.error?.let { errors += it }
            }
        }

        if (bucket == StorageBucket.OTHER) {
            // 前缀散件（bgm_ / sfx_）挂在 cacheDir 顶层，按名匹配累加。
            val prefixOutcome = walkPrefixFiles(File(appCtx.cacheDir), StoragePaths.otherPrefixFiles, acc)
            if (prefixOutcome.exists) {
                exists = true
                prefixOutcome.error?.let { errors += it }
            }
        }

        if (bucket == StorageBucket.AUDIO) {
            StoragePaths.audioDocRoot()?.let { doc ->
                val outcome = walkDoc(doc, acc)
                if (outcome.exists) {
                    exists = true
                    paths.add(doc.uri.toString())
                    outcome.error?.let { errors += it }
                }
            }
        }

        return BucketStat(
            bucket = bucket,
            bytes = acc.bytes,
            fileCount = acc.count,
            exists = exists,
            error = errors.firstOrNull(),
            paths = paths,
        )
    }

    private data class WalkOutcome(val exists: Boolean, val error: String?)

    private fun walkPlain(root: File, acc: WalkAccumulator): WalkOutcome {
        if (!root.exists()) return WalkOutcome(false, null)
        if (root.isFile) {
            acc.bytes += root.length()
            acc.count += 1
            return WalkOutcome(true, null)
        }
        val error = runCatching {
            root.walkTopDown().forEach { f ->
                if (f.isFile) {
                    acc.bytes += f.length()
                    acc.count += 1
                }
            }
        }.exceptionOrNull()?.let { it.message ?: it.javaClass.simpleName }
        return WalkOutcome(true, error)
    }

    private fun walkPrefixFiles(dir: File, prefixes: List<String>, acc: WalkAccumulator): WalkOutcome {
        if (!dir.isDirectory) return WalkOutcome(false, null)
        var matched = false
        val error = runCatching {
            dir.listFiles()?.forEach { f ->
                if (f.isFile && prefixes.any { f.name.startsWith(it) }) {
                    matched = true
                    acc.bytes += f.length()
                    acc.count += 1
                }
            }
        }.exceptionOrNull()?.let { it.message ?: it.javaClass.simpleName }
        return WalkOutcome(matched, error)
    }

    private fun walkDoc(doc: FileDoc, acc: WalkAccumulator): WalkOutcome {
        if (!doc.exists()) return WalkOutcome(false, null)
        val error = runCatching { walkDocRec(doc, acc) }
            .exceptionOrNull()?.let { it.message ?: it.javaClass.simpleName }
        return WalkOutcome(true, error)
    }

    private fun walkDocRec(doc: FileDoc, acc: WalkAccumulator) {
        val children = doc.list() ?: return
        children.forEach { child ->
            if (child.isDir) {
                walkDocRec(child, acc)
            } else {
                acc.bytes += child.size.coerceAtLeast(0L)
                acc.count += 1
            }
        }
    }
}
