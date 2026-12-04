package io.legado.app.core.data.parse

import java.io.File

/**
 * 内核数据域单测共享小工具：定位仓内真实 asset 文本。
 *
 * 为什么放测试侧：core main 不读盘（纯 JVM 注入口径）；集成测需要回源数据包
 * 核对表头 / 行数时，由测试侧沿 user.dir 向上找仓库根，文件缺失返回 null，
 * 测试用 `Assume.assumeTrue` 跳过而不是 fail。
 */
internal object ParseTestAssets {

    /** 数据包目录相对仓库根的前缀。 */
    private const val REL_DIR = "app/src/main/assets"

    /** 按资产相对路径读取 UTF-8 文本；找不到 / 读失败返回 null。 */
    fun readText(relative: String): String? {
        val file = locate(relative) ?: return null
        return runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
    }

    /** 按资产相对路径定位文件；沿当前工作目录向上最多六级找仓库根。 */
    fun locate(relative: String): File? {
        var dir = File(System.getProperty("user.dir"))
        repeat(6) {
            val candidate = File(dir, "$REL_DIR/$relative")
            if (candidate.isFile) return candidate
            dir = dir.parentFile ?: return null
        }
        return null
    }
}
