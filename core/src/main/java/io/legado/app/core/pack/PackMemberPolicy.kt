package io.legado.app.core.pack

/**
 * 数据包成员类型拦截（总规格 §6.0 / §6.6）：
 * 数据包只承载数据成员（文本、表格、二进制词典、图片等），可执行件与脚本类型一律拒收，
 * 避免片内夹带可在宿主侧求值的 JS / 脚本 / 原生库，堵住「按需包变代码执行入口」的口子。
 *
 * 口径：按成员相对路径末段扩展名判定；无扩展名或数据类扩展名放行。拦截在解包落位与
 * 成员核对两侧同时生效，单侧漏判由另一侧兜底。
 */
object PackMemberPolicy {

    /**
     * 拒扩展名表：脚本、可执行、原生库、安装包、压缩归档。
     * 新增可执行类型先登记到此表，不许在安装器里散写字面量。
     */
    private val DENIED_EXTENSIONS: Set<String> = setOf(
        // 脚本 / 求值语言
        "js", "jsh", "jsx", "ts", "tsx", "mjs", "cjs", "sh", "bash", "bat", "cmd",
        "ps1", "psm1", "vbs", "py", "rb", "lua", "pl", "dart", "php",
        // 原生库 / 可执行 / 包体
        "exe", "dll", "so", "dex", "jar", "aar", "apk", "elf", "scr", "com", "msi",
        // 归档（避免借归档二次夹带）
        "zip", "tar", "gz", "rar", "7z",
    )

    /**
     * 判定成员是否被类型策略拒收。
     *
     * @return null 表示放行；非空字符串为拒收原因（可回源到拦截点）。
     */
    fun rejectReason(entryName: String): String? {
        val normalized = entryName.trim().replace('\\', '/')
        val fileName = normalized.substringAfterLast('/')
        val ext = fileName.substringAfterLast('.', "").lowercase()
        if (ext.isEmpty()) return null
        return if (ext in DENIED_EXTENSIONS) {
            "成员类型被拒：.$ext 属于可执行 / 脚本 / 归档类型，不允许进数据包"
        } else {
            null
        }
    }
}
