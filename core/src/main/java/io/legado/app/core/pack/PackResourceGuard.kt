package io.legado.app.core.pack

/**
 * 内容资源白名单类型（v3 §6.0 / 总清单 §8）：包内只放数据资源——
 * JSON / GLB / 纹理 / 音频 / 模板；可执行脚本、机器码、代码扩展一律拒收，不进挂载链路。
 *
 * 为什么类型白名单与扩展黑名单双闸：类型声明管「这份资源打算是什么」，扩展黑名单管
 * 「文件名后缀实际是什么」；任一闸命中都留诊断，不靠单一口径放行。
 */
enum class PackResourceKind(
    /** 清单 wire 口径小写键名；解析侧归一化大小写。 */
    val wire: String,
    /** 该类型允许的文件后缀（不含点，小写）。 */
    val extensions: Set<String>,
) {
    JSON("json", setOf("json")),
    GLB("glb", setOf("glb")),
    TEXTURE("texture", setOf("png", "jpg", "jpeg", "webp", "ktx", "basis", "astc")),
    AUDIO("audio", setOf("mp3", "ogg", "wav", "m4a", "flac")),
    TEMPLATE("template", setOf("template", "tpl", "fdt"));

    companion object {
        private val BY_WIRE: Map<String, PackResourceKind> =
            values().associateBy { it.wire }

        /** 按 wire 名取类型；未知名返 null，由调用侧落诊断而不是猜一个类型。 */
        fun fromWire(name: String?): PackResourceKind? = BY_WIRE[name?.trim()?.lowercase()]
    }
}

/**
 * 资源路径 / 后缀安全闸：路径穿越、可执行脚本后缀统一在这一处判定，
 * 供 [PackVerifier] 与管理器挂载前复核复用，不另立第二套口径。
 */
object PackResourceGuard {

    /**
     * 可执行 / 脚本 / 代码扩展黑名单：命中即拒收。
     * 覆盖机器码（so/dex/jar/…）、脚本（sh/py/lua/js/…）、容器（apk/…）与浏览器字节码（wasm）；
     * 私有格式 .elp/.ns/.npk/NBT 不在白名单，本闸不复制。
     */
    private val EXECUTABLE_EXTENSIONS: Set<String> = setOf(
        "so", "dex", "jar", "aar", "apk", "class", "dylib", "dll", "exe",
        "sh", "bash", "bat", "cmd", "ps1", "py", "lua", "js", "mjs", "cjs",
        "wasm", "rb", "pl", "tcl", "dart", "jsa", "sym", "bin",
    )

    /** 取路径后缀（小写，不含点）；无后缀返空串。 */
    fun extensionOf(path: String): String {
        val base = path.trim().replace('\\', '/').substringAfterLast('/')
        return base.substringAfterLast('.', "").lowercase()
    }

    /** 后缀命中可执行 / 脚本黑名单。 */
    fun isExecutableExtension(path: String): Boolean =
        extensionOf(path) in EXECUTABLE_EXTENSIONS

    /**
     * 路径安全判定：拒绝绝对路径、反斜杠分隔、Windows 盘符、`..` 穿越段、NUL 字符。
     * 反斜杠单独拒：跨平台统一正斜杠口径，避免 `\..\` 类绕过；盘符前缀兜底 Windows 相对挂载。
     */
    fun isSafePath(path: String): Boolean {
        if (path.isEmpty()) return false
        if ('\u0000' in path) return false
        if (path.startsWith("/")) return false
        if ('\\' in path) return false
        if (path.matches(Regex("^[A-Za-z]:/.*"))) return false
        return path.trim().split('/').none { it == ".." }
    }

    /**
     * 成员路径复核；返回诊断文案，null 表示放行。
     * 先判路径安全，再判可执行后缀；两类问题不互相覆盖，逐条留痕。
     */
    fun guardMember(path: String): String? {
        if (!isSafePath(path)) return "成员路径非法：$path（拒绝绝对路径 / 反斜杠 / .. 穿越 / 盘符）"
        if (isExecutableExtension(path)) return "成员后缀属可执行 / 脚本黑名单：$path"
        return null
    }
}
