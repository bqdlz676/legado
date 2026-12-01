package io.legado.app.help.skin

import android.content.Context
import io.legado.app.utils.LogUtils
import java.io.File

/**
 * Q-865 视觉槽目录布局常量与首次初始化。
 *
 * 槽根为运行时可写目录 `user_skin/`（契约 §五：不是 `assets/`，assets 随 APK 固化且运行期只读，
 * 用户无法放入或替换）。生产优先外部存储目录 `getExternalFilesDir(null)/user_skin/`，
 * 外部不可用时回落内部 `filesDir/user_skin/`；仓内先例见 `help/BottomBarSkinManager.kt:39`
 * 对 `filesDir/bottomBarSkins` 的同款用法。
 *
 * 降级口径（前提 C）：建目录失败只记日志、不抛异常；根目录不可写时上层所有读取返回 null。
 */
object UserSkinPaths {

    private const val TAG = "UserSkinPaths"

    /** 槽根目录名，置于 filesDir / externalFilesDir 之下。 */
    const val ROOT_DIR_NAME = "user_skin"

    /** 族槽子目录：卡片底 / 图标 / 字体 / 启动序列帧 / 画板笔刷纸纹 / 地图壳贴图 / 阅读主题。 */
    const val DIR_CARD_BG = "card_bg"
    const val DIR_ICONS = "icons"
    const val DIR_FONTS = "fonts"
    const val DIR_SPLASH = "splash_frames"
    const val DIR_INK = "ink"
    const val DIR_MAP = "map"
    const val DIR_THEME = "cover_theme"

    /** 首次初始化需要幂等建好的族子目录清单。 */
    private val FAMILY_DIRS = listOf(
        DIR_CARD_BG, DIR_ICONS, DIR_FONTS, DIR_SPLASH, DIR_INK, DIR_MAP, DIR_THEME
    )

    /**
     * 解析生产槽根：外部存储可写优先，回落内部 filesDir；两个候选都建目录失败时，
     * 仍返回最后一个候选路径，让上层走「文件缺失 → null 降级」通路，而不是在这里抛。
     */
    fun resolveRoot(context: Context): File {
        val external = runCatching { context.getExternalFilesDir(null) }.getOrNull()
        val candidates = listOfNotNull(
            external?.let { File(it, ROOT_DIR_NAME) },
            File(context.filesDir, ROOT_DIR_NAME)
        )
        return candidates.firstOrNull { ensureRoot(it) != null } ?: candidates.last()
    }

    /**
     * 幂等建根目录与族子目录。任何 IO 异常吞掉只记日志；返回 null 表示该目录不可写。
     * 为什么不 require 成功：前提 C 要求槽目录缺失时功能路径仍走通，初始化失败不能成崩溃点。
     */
    fun ensureRoot(root: File): File? = runCatching {
        if (!root.exists() && !root.mkdirs()) {
            LogUtils.d(TAG, "槽根目录创建失败: ${root.absolutePath}")
            return@runCatching null
        }
        if (!root.isDirectory) {
            LogUtils.d(TAG, "槽根路径存在但不是目录: ${root.absolutePath}")
            return@runCatching null
        }
        FAMILY_DIRS.forEach { name ->
            runCatching {
                File(root, name).takeIf { dir -> dir.isDirectory || dir.mkdirs() }
            }
        }
        root
    }.getOrNull()
}
