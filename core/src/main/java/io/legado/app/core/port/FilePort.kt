package io.legado.app.core.port

/**
 * 文件读写端口（副作用端口，实现可换）。
 *
 * 为什么需要它：缓存落盘、导出文本、读取内置 / 下载资源等都要碰文件系统；功能逻辑一旦
 * 直调 `java.io.File` / 平台目录句柄，纯 JVM 单测就要造临时目录才能跑。本端口把
 * 「按相对路径读写字节 / 文本」抽象出去：生产实现落真实文件系统，测试实现落内存路径表。
 *
 * 谁消费它：core 内需要持久化缓存或导出文本的编排器官；消费方只拿路径字符串，不接触
 * 平台根目录与文件句柄。
 *
 * 边界：路径视为实现层内部的相对标识，本端口不做路径合法性裁决（越权 / 穿越由生产
 * 实现层拒绝并返回失败）；文本编解码固定 UTF-8；读不到返回 `null`，写 / 删失败返回
 * `false`，不抛异常。零平台包依赖（不引用任何平台 / ui 包）。
 */
interface FilePort {

    /** 路径是否已有内容；不存在返回 `false`。 */
    fun exists(path: String): Boolean

    /** 按路径读全部字节；不存在 / 读取失败返回 `null`。 */
    fun readBytes(path: String): ByteArray?

    /** 按路径写入字节（覆盖语义）；成功返回 `true`，失败返回 `false`。 */
    fun writeBytes(path: String, bytes: ByteArray): Boolean

    /** 按 UTF-8 读文本；不存在 / 解码失败返回 `null`。 */
    fun readText(path: String): String?

    /** 按 UTF-8 写文本（覆盖语义）；成功返回 `true`，失败返回 `false`。 */
    fun writeText(path: String, text: String): Boolean

    /** 删除路径内容；不存在时返回 `false`，删除成功返回 `true`。 */
    fun delete(path: String): Boolean
}

/**
 * 内存假实现：路径 → 字节数组的内存表，供别的器官写单测时注入。
 *
 * 为什么字节而不是文本入表：`readText` / `writeText` 的编解码路径也需要被测到，
 * 表底存字节才能区分「字节在、文本解码失败」与「字节不在」两种边界。
 */
class FakeFilePort : FilePort {

    private val delegate: MutableMap<String, ByteArray> = LinkedHashMap()

    override fun exists(path: String): Boolean = delegate.containsKey(path)

    override fun readBytes(path: String): ByteArray? = delegate[path]?.copyOf()

    override fun writeBytes(path: String, bytes: ByteArray): Boolean {
        if (path.isEmpty()) return false
        delegate[path] = bytes.copyOf()
        return true
    }

    override fun readText(path: String): String? =
        delegate[path]?.let { String(it, Charsets.UTF_8) }

    override fun writeText(path: String, text: String): Boolean =
        writeBytes(path, text.toByteArray(Charsets.UTF_8))

    override fun delete(path: String): Boolean = delegate.remove(path) != null
}
