package io.legado.app.core.data.source

import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream

/**
 * 资产源接缝：按 assets 相对路径取字节流 / 在场判定 / 字节数。
 *
 * 为什么单独成缝：core 内核不绑定 Android 包；assets 在 Android 侧由 AssetManager 供数，
 * 在桌面 / 测试侧由文件目录供数。本接口把两种供数收口到同一组方法，内核只认路径，
 * 不关心字节从哪来。失败一律返 null / -1，不抛异常穿透（缺数据不崩，C3 口径）。
 */
interface AssetSource {

    /** 打开相对路径的字节流；缺件 / 读失败返回 null。调用方负责关闭流。 */
    fun open(path: String): InputStream?

    /** 路径是否为在场文件；目录 / 缺件返回 false，不抛异常。 */
    fun exists(path: String): Boolean

    /** 在场文件字节数；缺件返回 -1（与 0 字节空文件区分，便于清单比对落漂移而非缺失）。 */
    fun bytes(path: String): Long

    /**
     * 列举指定前缀下的资产文件相对路径（只列文件、不列目录条目；路径以 `/` 分隔）。
     *
     * 前缀为空串表示列举全部在场文件；前缀非法（含 `..`）、目录不存在或不可读时返回空表，
     * 不抛异常穿透。供装配层枚举某域资产清单（如注疏表目录），内核不持平台类型。
     */
    fun list(prefix: String): List<String>
}

/**
 * 桌面 / 测试实现：根目录下解析相对路径。
 *
 * 适用条件：纯 JVM 测试与桌面装配；路径做 `..` 目录穿越拦截，禁止穿出根目录。
 */
class FileAssetSource(
    private val rootDir: File,
) : AssetSource {

    override fun open(path: String): InputStream? {
        val file = resolve(path) ?: return null
        return runCatching { FileInputStream(file) }.getOrNull()
    }

    override fun exists(path: String): Boolean = resolve(path)?.isFile == true

    override fun bytes(path: String): Long {
        val file = resolve(path) ?: return -1L
        return if (file.isFile) file.length() else -1L
    }

    override fun list(prefix: String): List<String> {
        val safePrefix = prefix.trim().replace('\\', '/').removePrefix("/")
        // 目录穿越口径与 [resolve] 一致：含 `..` 的前缀直接返空表，不遍历根目录。
        if (safePrefix.split("/").any { it == ".." }) return emptyList()
        val root = runCatching { rootDir.canonicalFile }.getOrNull() ?: return emptyList()
        val out = ArrayList<String>()
        runCatching {
            root.walkTopDown().filter { it.isFile }.forEach { file ->
                val rel = root.toPath().relativize(file.toPath()).toString().replace('\\', '/')
                if (safePrefix.isEmpty() || rel.startsWith(safePrefix)) out += rel
            }
        }
        return out.sorted()
    }

    /** 归一化相对路径并拦截目录穿越；越界 / 非法路径返回 null。 */
    private fun resolve(path: String): File? {
        val safe = path.trim().replace('\\', '/').removePrefix("/")
        if (safe.isEmpty() || safe.split("/").any { it == ".." }) return null
        return runCatching {
            val root = rootDir.canonicalFile
            val child = File(root, safe).canonicalFile
            if (child.path == root.path || child.path.startsWith(root.path + File.separator)) child else null
        }.getOrNull()
    }
}

/**
 * Android 侧注入实现：外部 lambda 按路径给字节数组，内核不持有任何平台类型。
 *
 * 适用条件：生产装配把 AssetManager 读出的字节包成 lambda 注入；测试可注入内存映射。
 */
class MapAssetSource(
    private val assetsProvider: (path: String) -> ByteArray?,
) : AssetSource {

    override fun open(path: String): InputStream? =
        assetsProvider(path)?.let { ByteArrayInputStream(it) }

    override fun exists(path: String): Boolean = assetsProvider(path) != null

    override fun bytes(path: String): Long = assetsProvider(path)?.size?.toLong() ?: -1L

    /**
     * lambda 供给侧只按单路径回字节，无键枚举行能，列举恒空。
     * 需要目录枚举的装配场景（如按前缀捞注疏表）走文件 / Android 实现，不用本件。
     */
    override fun list(prefix: String): List<String> = emptyList()
}
