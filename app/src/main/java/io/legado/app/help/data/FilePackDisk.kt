package io.legado.app.help.data

import io.legado.app.core.pack.PackDiskPort
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream

/**
 * 数据包落盘口的生产实现：所有相对路径都落在 [root] 之下。
 *
 * 为什么需要它：core 侧只有内存假实现（[io.legado.app.core.pack.MemPackDisk]），
 * 真实设备上「下载 → 校验 → 解包 → 原子改名」必须落真实文件系统；把 File 句柄挡在这层里，
 * core 仍只依赖接缝，单测不受影响。
 *
 * 越权口径：任何含 `..` 或绝对路径的入参一律拒绝（返 false / null / -1），
 * 不让上层拼错路径把文件写到 root 之外；这类错误只影响一次读，不影响 App 启动。
 *
 * @param root 落盘根目录（生产用 `filesDir`，与 [io.legado.app.core.pack.PackLayout.ROOT] 的
 *   `pack/` 前缀拼出真正的包目录）。
 */
class FilePackDisk(private val root: File) : PackDiskPort {

    /** 相对路径 → 真实文件；越权或非法路径返 null，由各方法按「缺件」口径回落。 */
    private fun file(path: String): File? {
        val clean = path.trim().trimStart('/')
        if (clean.isEmpty()) return null
        if (clean.contains("..")) return null
        return File(root, clean)
    }

    override fun exists(path: String): Boolean = file(path)?.exists() == true

    override fun length(path: String): Long {
        val f = file(path) ?: return -1L
        return if (f.isFile) f.length() else -1L
    }

    override fun openRead(path: String): InputStream? = runCatching {
        val f = file(path) ?: return null
        if (!f.isFile) null else FileInputStream(f)
    }.getOrNull()

    override fun openWrite(path: String): OutputStream? = runCatching {
        val f = file(path) ?: return null
        f.parentFile?.mkdirs()
        FileOutputStream(f, false)
    }.getOrNull()

    override fun openAppend(path: String): OutputStream? = runCatching {
        val f = file(path) ?: return null
        f.parentFile?.mkdirs()
        FileOutputStream(f, true)
    }.getOrNull()

    override fun delete(path: String): Boolean = runCatching {
        val f = file(path) ?: return false
        if (!f.exists()) return false
        if (f.isDirectory) f.deleteRecursively() else f.delete()
    }.getOrDefault(false)

    override fun mkdir(path: String): Boolean = runCatching {
        val f = file(path) ?: return false
        f.isDirectory || f.mkdirs()
    }.getOrDefault(false)

    override fun rename(from: String, to: String): Boolean = runCatching {
        val src = file(from) ?: return false
        val dst = file(to) ?: return false
        if (!src.exists()) return false
        dst.parentFile?.mkdirs()
        // 目标已存在时先清掉，保证 rename 是「整体替换」语义而不是失败。
        if (dst.exists()) {
            if (dst.isDirectory) dst.deleteRecursively() else dst.delete()
        }
        src.renameTo(dst)
    }.getOrDefault(false)

    override fun children(dir: String): List<String> = runCatching {
        val f = file(dir) ?: return emptyList()
        f.list()?.toList() ?: emptyList()
    }.getOrDefault(emptyList())

    override fun freeBytes(): Long = runCatching { root.usableSpace }.getOrDefault(-1L)
}
