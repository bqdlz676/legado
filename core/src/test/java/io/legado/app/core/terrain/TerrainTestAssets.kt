package io.legado.app.core.terrain

import java.io.File

/**
 * 地形内核单测共享小工具：定位仓内真实高程瓦片资产。
 *
 * 为什么放测试侧：core main 不读盘（纯 JVM 注入口径）；集成核对需要回源真实 PNG 时，
 * 由测试侧沿 user.dir 向上找仓库根，文件缺失返回 null，测试用 assumeTrue / 断言跳过。
 */
internal object TerrainTestAssets {

    /** 数据包目录相对仓库根的前缀。 */
    private const val REL_DIR = "app/src/main/assets"

    /** 按资产相对路径定位文件；找不到返回 null。 */
    fun locate(relative: String): File? {
        var dir = File(System.getProperty("user.dir"))
        repeat(6) {
            val candidate = File(dir, "$REL_DIR/$relative")
            if (candidate.isFile) return candidate
            dir = dir.parentFile ?: return null
        }
        return null
    }

    /** 按资产相对路径读字节；找不到 / 读失败返回 null。 */
    fun readBytes(relative: String): ByteArray? =
        locate(relative)?.let { runCatching { it.readBytes() }.getOrNull() }

    /** world 层级瓦片目录列表（相对 assets 根）；缺目录返回空列表。 */
    fun worldLevelDir(z: Int): File? =
        locate("map/heightmaps/world/z$z/_index.json")?.parentFile
}
