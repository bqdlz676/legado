package io.legado.app.help

import android.content.Context
import io.legado.app.core.pack.PackDiskPort
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID

/**
 * [PackDiskPort] 的生产实现：打包临时件 / 暂存目录 / 正式目录 / 已装索引落应用私有
 * `filesDir/pack` 目录，进程重启后正式目录与索引仍在。
 *
 * 〔路径口径〕入参视为实现层内部相对标识：前导斜杠 / 反斜杠归一后去掉；`..` 穿越段、
 * 空段、绝对路径一律拒绝（返 null / false / -1，不抛穿透）。解析结果经 canonical 归一
 * 后必须仍在根目录之内，越界不落地。
 *
 * 〔原子写口径〕截断写 / 追加写先落同目录临时文件（`<目标名>.tmp-<uuid>`），关流时才
 * rename 到目标路径；断电 / 崩溃只可能留下未改名的临时件，正式文件要么完整存在、要么
 * 不存在，不出现半写坏包。追加写先把旧字节拷进临时件再续尾。
 *
 * 〔失败口径〕任何读写失败返 null / false / -1，不把平台异常抛给 core 调用方；目录不
 * 存在时按需自创建，不等上层先 mkdir。
 */
class AndroidPackDiskPort(context: Context) : PackDiskPort {

    private val root: File = File(context.applicationContext.filesDir, PACK_ROOT)

    override fun exists(path: String): Boolean =
        resolve(path)?.let { it.isFile || it.isDirectory } ?: false

    override fun length(path: String): Long {
        val file = resolve(path) ?: return -1L
        return if (file.isFile) file.length() else -1L
    }

    override fun openRead(path: String): InputStream? {
        val file = resolve(path) ?: return null
        return runCatching { FileInputStream(file) }.getOrNull()
    }

    override fun openWrite(path: String): OutputStream? = openSink(path, append = false)

    override fun openAppend(path: String): OutputStream? = openSink(path, append = true)

    override fun delete(path: String): Boolean {
        val file = resolve(path) ?: return false
        return runCatching { file.deleteRecursively() }.getOrDefault(false)
    }

    override fun mkdir(path: String): Boolean {
        val dir = resolve(path) ?: return false
        return runCatching { dir.exists() || dir.mkdirs() }.getOrDefault(false)
    }

    override fun rename(from: String, to: String): Boolean {
        val src = resolve(from) ?: return false
        val dst = resolve(to) ?: return false
        if (!src.exists()) return false
        return runCatching {
            dst.parentFile?.mkdirs()
            src.renameTo(dst)
        }.getOrDefault(false)
    }

    override fun children(dir: String): List<String> {
        val folder = resolve(dir) ?: return emptyList()
        if (!folder.isDirectory) return emptyList()
        return runCatching { folder.list()?.toList().orEmpty() }.getOrDefault(emptyList())
    }

    override fun freeBytes(): Long =
        runCatching { root.usableSpace }.getOrDefault(-1L)

    /** 打开原子写槽：先备临时件，关流时 rename 提交；追加写先拷旧字节。 */
    private fun openSink(path: String, append: Boolean): OutputStream? {
        val target = resolve(path) ?: return null
        return runCatching {
            target.parentFile?.mkdirs()
            val temp = File(target.parentFile, "${target.name}.$TMP_SUFFIX-${UUID.randomUUID()}")
            AtomicSink(target, temp, append)
        }.getOrNull()
    }

    /** 归一化相对路径并做根目录约束；越界 / 非法返 null。 */
    private fun resolve(path: String): File? {
        val safe = path.trim().replace('\\', '/').removePrefix("/")
        if (safe.isEmpty()) return null
        val segments = safe.split("/")
        if (segments.any { it.isEmpty() || it == ".." }) return null
        return runCatching {
            val rootCanon = root.canonicalFile
            val childCanon = File(rootCanon, safe).canonicalFile
            if (childCanon.path == rootCanon.path ||
                childCanon.path.startsWith(rootCanon.path + File.separator)
            ) childCanon else null
        }.getOrNull()
    }

    /**
     * 关流提交的写槽：字节先落临时文件；close 时 flush 后 rename 到目标，失败清临时件。
     * 由 [openSink] 构造，外部不直调。
     */
    private class AtomicSink(
        private val target: File,
        private val temp: File,
        append: Boolean,
    ) : OutputStream() {

        private val out: FileOutputStream

        init {
            if (append && target.isFile) {
                // 追加：旧字节先拷进临时件，后续写入续在尾部。
                FileOutputStream(temp, false).use { copy ->
                    FileInputStream(target).use { it.copyTo(copy) }
                }
                out = FileOutputStream(temp, true)
            } else {
                out = FileOutputStream(temp, false)
            }
        }

        override fun write(b: Int) {
            out.write(b)
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            out.write(b, off, len)
        }

        override fun close() {
            runCatching {
                out.flush()
                out.close()
                if (target.exists()) target.delete()
                if (!temp.renameTo(target)) {
                    temp.delete()
                    throw IllegalStateException("临时件改名目标失败：$target")
                }
            }.onFailure { temp.delete() }
            super.close()
        }
    }

    companion object {
        /** 打包域在私有目录下的根名；与 core 侧 `PackLayout.ROOT` 同口径。 */
        private const val PACK_ROOT = "pack"

        /** 临时件名后缀：与正式成员 / 索引文件区分，便于清残留识别。 */
        private const val TMP_SUFFIX = "tmp"
    }
}
