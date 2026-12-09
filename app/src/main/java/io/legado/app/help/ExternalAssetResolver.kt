package io.legado.app.help

import android.content.Context
import java.io.File
import java.io.InputStream

/**
 * 外置资源包解析层（patch132，方案 A）。
 *
 * 背景：books / map / people 三棵大树从 APK 摘出后，运行时不再保证 APK assets 里有这些文件；
 * 本层统一做「外置解包目录优先 → APK assets 兜底」的解析链，所有字典 / 地图 / 人物 / 书库读取
 * 都经这里取流，避免各处直接 `assets.open(...)` 在包未导入时抛 FileNotFoundException。
 *
 * 容错口径（与既有字典表一致）：任一环节失败都返回 null / 空数组，由调用方判空降级为空态，
 * 绝不把启动或阅读路径拖成崩溃。
 */
object ExternalAssetResolver {

    /** 外置资源解包根目录：`<filesDir>/external-assets/`，资源包导入时解压到这里。 */
    fun externalRoot(context: Context): File = File(context.filesDir, "external-assets")

    /** 解包后的单个资产文件；未导入 / 不存在时返回 null。 */
    fun externalFile(context: Context, assetPath: String): File? {
        val safe = assetPath.trim().removePrefix("/")
        val f = File(externalRoot(context), safe)
        return if (f.isFile) f else null
    }

    /**
     * 打开资产流：外置包优先，APK assets 兜底。
     * 两处都没有时返回 null；调用方必须判空并走空态提示。
     */
    fun open(context: Context, assetPath: String): InputStream? {
        externalFile(context, assetPath)?.let { return it.inputStream() }
        return runCatching { context.assets.open(assetPath) }.getOrNull()
    }

    /**
     * 列目录：外置包优先；APK assets 兜底。两处都没有时返回 null。
     * 注意保持与 `AssetManager.list` 相同的口径：只返回目录下的直接子项名，不递归。
     */
    fun list(context: Context, assetDir: String): Array<String>? {
        val safe = assetDir.trim().removePrefix("/")
        val extDir = File(externalRoot(context), safe)
        if (extDir.isDirectory) return extDir.list() ?: emptyArray()
        return runCatching { context.assets.list(safe) }.getOrNull()
    }

    /** 资产是否可得（外置包或 APK assets 任一存在即可）。 */
    fun exists(context: Context, assetPath: String): Boolean =
        externalFile(context, assetPath) != null ||
            runCatching { context.assets.list(assetPath) != null }.getOrDefault(false)
}
