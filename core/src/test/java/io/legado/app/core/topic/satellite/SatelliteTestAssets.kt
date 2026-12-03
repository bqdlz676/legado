package io.legado.app.core.topic.satellite

import java.io.File

/**
 * 卫星专题单测共享小工具：定位仓内真实 asset 文本。
 *
 * 为什么放测试侧：core main 不读盘、不解析 JSON（纯 JVM 注入口径）；集成测需要回源
 * 数据包核对数值时，由测试侧沿 user.dir 向上找仓库根，文件缺失返回 null，测试用
 * `Assume.assumeNotNull` 跳过而不是 fail。
 */
internal object SatelliteTestAssets {

    /** 数据包目录相对仓库根的路径。 */
    private const val REL_DIR = "app/src/main/assets/topics/relativity"

    /** 按文件名读取数据包文本；找不到返回 null。 */
    fun readText(name: String): String? {
        val file = locate(name) ?: return null
        return runCatching { file.readText(Charsets.UTF_8) }.getOrNull()
    }

    /** 定位数据包内文件；沿当前工作目录向上最多六级找仓库根。 */
    private fun locate(name: String): File? {
        var dir = File(System.getProperty("user.dir"))
        repeat(6) {
            val candidate = File(dir, "$REL_DIR/$name")
            if (candidate.isFile) return candidate
            dir = dir.parentFile ?: return null
        }
        return null
    }

    /**
     * 从 JSON 原文里取某个键对应的首个数值（double）。取不到返回 null。
     * 仅用于集成测回源核对，不做通用 JSON 解析。
     */
    fun firstNumber(json: String, key: String): Double? {
        val regex = Regex("\"$key\"\\s*:\\s*(-?\\d+(?:\\.\\d+)?)")
        return regex.find(json)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
    }
}
