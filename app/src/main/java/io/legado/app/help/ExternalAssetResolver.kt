package io.legado.app.help

import android.content.Context
import java.io.File
import java.io.InputStream

/**
 * 外置资源包解析层（patch132，方案 A；patch144 首启健壮性加固）。
 *
 * 背景：books / map / people 三棵大树从 APK 摘出后，运行时不再保证 APK assets 里有这些文件；
 * 本层统一做「外置解包目录优先 → APK assets 兜底」的解析链，所有字典 / 地图 / 人物 / 书库读取
 * 都经这里取流，避免各处直接 `assets.open(...)` 在包未导入时抛 FileNotFoundException。
 *
 * 容错口径（与既有字典表一致）：任一环节失败都返回 null / 空数组，由调用方判空降级为空态，
 * 绝不把启动或阅读路径拖成崩溃。
 *
 * patch144 加固点：
 * - 纯 JVM 内核（[fileInRoot] / [openInRoot] / [listInRoot] / [existsInRoot]）只吃 `File` 根目录
 *   与注入的兜底 lambda，不碰 Android Context / AssetManager，宿主单测可直接喂临时目录驱动；
 *   Context 包装层只做句柄适配，不改口径。
 * - 路径收口：含 `..` 分量或绝对路径前缀的资产名在内核层直接判不存在，避免外置根被路径穿越。
 * - 文件流打开纳入 runCatching：TOCTOU（判存后、开流前被删）不再把异常抛到调用方。
 */
object ExternalAssetResolver {

    /** 外置资源解包根目录：`<filesDir>/external-assets/`，资源包导入时解压到这里。 */
    fun externalRoot(context: Context): File = File(context.filesDir, "external-assets")

    /** 解包后的单个资产文件；未导入 / 不存在时返回 null。 */
    fun externalFile(context: Context, assetPath: String): File? =
        fileInRoot(externalRoot(context), assetPath)

    /**
     * 打开资产流：外置包优先，APK assets 兜底。
     * 两处都没有时返回 null；调用方必须判空并走空态提示。
     */
    fun open(context: Context, assetPath: String): InputStream? =
        openInRoot(externalRoot(context), assetPath) { p ->
            runCatching { context.assets.open(p) }.getOrNull()
        }

    /**
     * 列目录：外置包优先；APK assets 兜底。两处都没有时返回 null。
     * 注意保持与 `AssetManager.list` 相同的口径：只返回目录下的直接子项名，不递归。
     */
    fun list(context: Context, assetDir: String): Array<String>? =
        listInRoot(externalRoot(context), assetDir) { p ->
            runCatching { context.assets.list(p) }.getOrNull()
        }

    /** 资产是否可得（外置包或 APK assets 任一存在即可）。 */
    fun exists(context: Context, assetPath: String): Boolean =
        existsInRoot(externalRoot(context), assetPath) { p ->
            runCatching { context.assets.list(p) != null }.getOrDefault(false)
        }

    // ── 纯 JVM 内核（无 Android 依赖，宿主单测可直接喂临时目录 / lambda） ──────────────────

    /**
     * 规范化资产相对路径；非法形态返回 null：空串、绝对路径前缀（前导 `/` / `\`、
     * Windows 盘符 `X:`）、含 `..` 逃逸分量。合法路径原样返回——不剥前导分隔符，
     * 避免 `/etc/passwd` 这类绝对前缀被降级成相对路径命中外置根。
     */
    internal fun normalizePath(assetPath: String): String? {
        val trimmed = assetPath.trim()
        if (trimmed.isEmpty()) return null
        if (trimmed.startsWith("/") || trimmed.startsWith("\\")) return null
        if (trimmed.length >= 2 && trimmed[1] == ':') return null
        val parts = trimmed.split('/', '\\')
        if (parts.any { it == ".." }) return null
        return trimmed
    }

    /** 根目录下的资产文件；不存在 / 非法路径 / 读盘异常均返回 null。 */
    internal fun fileInRoot(root: File, assetPath: String): File? {
        val safe = normalizePath(assetPath) ?: return null
        val f = File(root, safe)
        return runCatching { if (f.isFile) f else null }.getOrNull()
    }

    /**
     * 根目录优先开流；外置缺失或开流失败时交 [apkReader] 兜底；都不可得返回 null。
     * [apkReader] 为 null 时等价于「无 APK 兜底」的纯外置判定。
     */
    internal fun openInRoot(
        root: File,
        assetPath: String,
        apkReader: (String) -> InputStream?,
    ): InputStream? {
        fileInRoot(root, assetPath)?.let { local ->
            runCatching { local.inputStream() }.getOrNull()?.let { return it }
            // 外置文件判存后被删 / 不可读：不掩盖，继续走 APK 兜底。
        }
        return apkReader(assetPath)
    }

    /**
     * 根目录优先列直接子项；外置目录缺失时交 [apkLister] 兜底。
     * 口径：不递归；外置目录存在但不可列时返回空数组，不再下探 APK。
     */
    internal fun listInRoot(
        root: File,
        assetDir: String,
        apkLister: (String) -> Array<String>?,
    ): Array<String>? {
        val safe = normalizePath(assetDir) ?: return null
        val extDir = File(root, safe)
        val extListing = runCatching {
            extDir.takeIf { it.isDirectory }?.list()
        }.getOrNull()
        if (extListing != null) return extListing ?: emptyArray()
        return apkLister(safe)
    }

    /** 存在性判定：外置文件命中即 true，否则交 [apkProbe]。 */
    internal fun existsInRoot(
        root: File,
        assetPath: String,
        apkProbe: (String) -> Boolean,
    ): Boolean = fileInRoot(root, assetPath) != null || apkProbe(assetPath)
}
