package io.legado.app.core.pack

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream

/**
 * 数据包落盘接缝：下载临时件 / 暂存目录 / 正式目录 / 已装索引全部经此缝读写。
 *
 * 为什么单独成缝：安装器要做「写 .part → 校验 → 解包 staging → 原子 rename」两段落盘，
 * 直调 `java.io.File` 会把平台目录句柄带进 core，纯 JVM 单测无法造隔离环境；
 * 本缝把字节流 / 目录改名 / 剩余空间抽象出去，生产实现落真实文件系统，测试实现落内存表。
 *
 * 边界：路径视为实现层内部相对标识，越权 / 目录穿越由生产实现拒绝并返 false；
 * 任何读写失败一律返 null / false / -1，不抛异常穿透（缺盘不崩口径）。
 */
interface PackDiskPort {

    /** 路径是否在场文件。 */
    fun exists(path: String): Boolean

    /** 在场文件字节数；缺件返 -1。 */
    fun length(path: String): Long

    /** 打开只读字节流；缺件 / 失败返 null。调用方负责关流。 */
    fun openRead(path: String): InputStream?

    /** 打开截断写流；成功返回流，失败返 null。关闭时落盘。 */
    fun openWrite(path: String): OutputStream?

    /** 打开追加写流（断点续传用）；失败返 null。关闭时追加落盘。 */
    fun openAppend(path: String): OutputStream?

    /** 删除文件或目录子树；不存在返 false，成功返 true。 */
    fun delete(path: String): Boolean

    /** 建目录（含父级）；已存在返 true，失败返 false。 */
    fun mkdir(path: String): Boolean

    /** 原子改名 / 移动：文件或目录整体从 [from] 挪到 [to]；失败返 false。 */
    fun rename(from: String, to: String): Boolean

    /** 目录下直接子项名列表（不含分隔符）；非目录返空表。 */
    fun children(dir: String): List<String>

    /** 分区剩余可用字节；取不到返 -1（存储闸按「未知空间不放行」还是「放行」由调用侧定策略）。 */
    fun freeBytes(): Long
}

/**
 * 内存假实现：路径 → 字节数组表，供 core 单测注入；目录由文件路径前缀隐式推导。
 *
 * 为什么字节入表：追加 / 截断 / 改名三条落盘路径都要被测到，表底存字节才能区分
 * 「字节在」与「目录在」两种态；剩余空间由 [free] 字段直接拨。
 */
class MemPackDisk(
    /** 初始剩余空间字节；测试可中途改写。 */
    var free: Long = Long.MAX_VALUE,
) : PackDiskPort {

    private val files: MutableMap<String, ByteArray> = LinkedHashMap()

    override fun exists(path: String): Boolean = files.containsKey(normalize(path))

    override fun length(path: String): Long = files[normalize(path)]?.size?.toLong() ?: -1L

    override fun openRead(path: String): InputStream? =
        files[normalize(path)]?.let { java.io.ByteArrayInputStream(it.copyOf()) }

    override fun openWrite(path: String): OutputStream? = Sink(this, normalize(path), append = false)

    override fun openAppend(path: String): OutputStream? = Sink(this, normalize(path), append = true)

    override fun delete(path: String): Boolean {
        val root = normalize(path)
        val prefix = if (root.isEmpty()) "" else "$root/"
        val hit = files.keys.removeAll { it == root || it.startsWith(prefix) }
        return hit
    }

    override fun mkdir(path: String): Boolean = true

    override fun rename(from: String, to: String): Boolean {
        val fromKey = normalize(from)
        val toKey = normalize(to)
        if (fromKey.isEmpty() || toKey.isEmpty()) return false
        val moved = LinkedHashMap<String, ByteArray>()
        val prefix = "$fromKey/"
        for ((key, value) in files) {
            when {
                key == fromKey -> moved[toKey] = value
                key.startsWith(prefix) -> moved[toKey + "/" + key.removePrefix(prefix)] = value
                else -> moved[key] = value
            }
        }
        files.clear()
        files.putAll(moved)
        return true
    }

    override fun children(dir: String): List<String> {
        val root = normalize(dir)
        val prefix = if (root.isEmpty()) "" else "$root/"
        val out = LinkedHashSet<String>()
        for (key in files.keys) {
            if (!key.startsWith(prefix)) continue
            val rest = key.removePrefix(prefix)
            val seg = rest.substringBefore('/')
            if (seg.isNotEmpty()) out.add(seg)
        }
        return out.toList()
    }

    override fun freeBytes(): Long = free

    /** 关流时提交字节；append 先读旧字节拼尾。由内部 Sink 回调，外部不直调。 */
    internal fun commit(path: String, fresh: ByteArray, append: Boolean) {
        val merged = if (append) {
            val old = files[path] ?: ByteArray(0)
            old + fresh
        } else {
            fresh
        }
        files[path] = merged.copyOf()
    }

    /** 归一化相对路径：去前导斜杠与反斜杠；`..` 段拦截返空串由调用侧判失败。 */
    private fun normalize(path: String): String {
        val safe = path.trim().replace('\\', '/').removePrefix("/")
        if (safe.split("/").any { it == ".." }) return ""
        return safe
    }

    /** 关流提交的写槽：缓冲到 ByteArrayOutputStream，close 时一次性落表。 */
    private class Sink(
        private val disk: MemPackDisk,
        private val path: String,
        private val append: Boolean,
    ) : OutputStream() {
        private val buffer = ByteArrayOutputStream()

        override fun write(b: Int) {
            buffer.write(b)
        }

        override fun write(b: ByteArray, off: Int, len: Int) {
            buffer.write(b, off, len)
        }

        override fun close() {
            disk.commit(path, buffer.toByteArray(), append)
            super.close()
        }
    }
}
