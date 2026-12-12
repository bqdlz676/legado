package io.legado.app.ui.main.storage

import io.legado.app.utils.FileDoc
import io.legado.app.utils.delete
import io.legado.app.utils.list
import splitties.init.appCtx
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** 单类清理结论：成功带回真实释放字节与删除件数；失败带可人读原因。 */
internal sealed class CleanOutcome {

    /**
     * 清理完成（含部分残留）。
     *
     * @property freedBytes 清理前后两次实测字节相减的真实释放量；目录未变时为 0。
     * @property fileCount 本次尝试删除的顶层子件数（目录按一件计）。
     * @property note 部分失败 / 残留的说明；null 表示整类无报错。
     */
    data class Done(val freedBytes: Long, val fileCount: Int, val note: String?) : CleanOutcome()

    /** 整类删除未能执行：[reason] 收口首个异常文案，页面挂失败触点可重试。 */
    data class Failed(val reason: String) : CleanOutcome()
}

private class DeleteCounters(var deleted: Int = 0)

/**
 * 分类清理执行口。
 *
 * 口径：
 * - 删除前后各跑一次真实目录遍历，释放字节 = 前 - 后，不用文件数 × 估算大小充数；
 * - 普通类别只删各落盘根的子件，保留根目录本身；
 * - 数据包只删 `.part` 临时件与 `.staging` 解包暂存，正式落位目录 / 索引 / 已装外置资源保留；
 * - 所有删除动作包在 runCatching 里逐件收口，单件失败不拖垮整类，异常上交页面呈现。
 */
internal object StorageCleaner {

    suspend fun clean(bucket: StorageBucket): CleanOutcome = withContext(Dispatchers.IO) {
        runCatching { doClean(bucket) }
            .getOrElse { CleanOutcome.Failed(it.message ?: it.javaClass.simpleName) }
    }

    private fun doClean(bucket: StorageBucket): CleanOutcome {
        val before = StorageStats.bucketBytes(bucket)
        val counters = DeleteCounters()
        val failures = mutableListOf<String>()

        when (bucket) {
            StorageBucket.PACK -> cleanPack(counters, failures)
            else -> {
                StoragePaths.plainRoots(bucket).forEach { clearRootChildren(it, counters, failures) }
                if (bucket == StorageBucket.OTHER) clearPrefixFiles(counters, failures)
                if (bucket == StorageBucket.AUDIO) clearAudioDoc(counters, failures)
            }
        }

        val after = StorageStats.bucketBytes(bucket)
        val freed = (before - after).coerceAtLeast(0L)
        return when {
            failures.isNotEmpty() && counters.deleted == 0 ->
                CleanOutcome.Failed(failures.first())
            else ->
                CleanOutcome.Done(freed, counters.deleted, failures.firstOrNull())
        }
    }

    /** 删根目录下的子件（文件 / 子目录整体递归），保留根目录；根不存在视为无事可做。 */
    private fun clearRootChildren(root: File, counters: DeleteCounters, failures: MutableList<String>) {
        if (!root.exists()) return
        if (root.isFile) {
            val ok = runCatching { root.delete() }.getOrDefault(false)
            if (ok) counters.deleted++ else failures += "删除失败：${root.name}"
            return
        }
        root.listFiles()?.forEach { child ->
            val ok = runCatching { child.deleteRecursively() }.getOrDefault(false)
            if (ok) counters.deleted++ else failures += "删除失败：${child.name}"
        }
    }

    /** 数据包：只清下载临时件与解包暂存；正式包目录、installed.json、外置资源保留。 */
    private fun cleanPack(counters: DeleteCounters, failures: MutableList<String>) {
        val packRoot = StoragePaths.packRoot
        if (packRoot.isDirectory) {
            packRoot.listFiles()?.forEach { child ->
                val isPart = child.isFile && child.name.endsWith(".part")
                val isStaging = child.isDirectory && child.name.endsWith(".staging")
                if (!isPart && !isStaging) return@forEach
                val ok = runCatching {
                    if (child.isDirectory) child.deleteRecursively() else child.delete()
                }.getOrDefault(false)
                if (ok) counters.deleted++ else failures += "删除失败：${child.name}"
            }
        }
        // externalAssetsRoot（已装外置资源）不在清理口径内。
    }

    /** 「其它」前缀散件：BGM / 音效临时文件。 */
    private fun clearPrefixFiles(counters: DeleteCounters, failures: MutableList<String>) {
        val dir = appCtx.cacheDir
        if (!dir.isDirectory) return
        dir.listFiles()?.forEach { f ->
            if (f.isFile && StoragePaths.otherPrefixFiles.any { f.name.startsWith(it) }) {
                val ok = runCatching { f.delete() }.getOrDefault(false)
                if (ok) counters.deleted++ else failures += "删除失败：${f.name}"
            }
        }
    }

    /** 音频 SAF 根：逐子件删除（DocumentFile.delete 递归目录）；未选树视为无事可做。 */
    private fun clearAudioDoc(counters: DeleteCounters, failures: MutableList<String>) {
        val doc: FileDoc = StoragePaths.audioDocRoot() ?: return
        doc.list()?.forEach { child ->
            val ok = runCatching { child.delete(); true }.getOrDefault(false)
            if (ok) counters.deleted++ else failures += "删除失败：${child.name}"
        }
    }
}
