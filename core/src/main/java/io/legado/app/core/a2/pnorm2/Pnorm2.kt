package io.legado.app.core.a2.pnorm2

/**
 * 路径归一内核（纯计算）。
 *
 * 职责边界：只吃 `String`，不读文件、不接 IO、不持线程、不读时钟、无可变全局。
 * 折叠 `.` / `..`、压缩重复分隔符、保留前导绝对路径标记、按开关保留尾部分隔符；
 * `..` 越根时夹取到根并留痕 [Pnorm2Mark.CLAMPED]。
 *
 * 与上层边界：不做大小写归一、不做编码转义、不解析盘符 / 协议；分隔符只认 `/`。
 */
object Pnorm2 {

    private const val SEP = '/'
    private const val NUL = '\u0000'

    /**
     * 归一一条路径字符串。
     *
     * @param path 输入路径；含 NUL 判 [Pnorm2Mark.INVALID]，空白判 [Pnorm2Mark.ASSUMED]
     * @param keepTrailingSlash 是否保留原串尾部分隔符；默认去除，根路径 `/` 始终保留
     */
    fun normalize(path: String, keepTrailingSlash: Boolean = false): Pnorm2Result {
        if (path.contains(NUL)) {
            return Pnorm2Result(path, emptyList(), Pnorm2Mark.INVALID, escapedRoot = false, absolute = false)
        }
        if (path.isBlank()) {
            return Pnorm2Result("", emptyList(), Pnorm2Mark.ASSUMED, escapedRoot = false, absolute = false)
        }

        val absolute = path.startsWith(SEP)
        val body = if (absolute) path.substring(1) else path
        val outcome = Pnorm2Fold.fold(body.split(SEP))

        val rebuilt = when {
            absolute && outcome.stack.isEmpty() -> SEP.toString()
            absolute -> SEP + outcome.stack.joinToString(SEP.toString())
            else -> outcome.stack.joinToString(SEP.toString())
        }
        val keepTrailing = keepTrailingSlash && path.endsWith(SEP) && rebuilt != SEP
        val normalized = if (keepTrailing) rebuilt + SEP else rebuilt

        val mark = if (outcome.escapedRoot) Pnorm2Mark.CLAMPED else Pnorm2Mark.PLAIN
        return Pnorm2Result(
            normalized = normalized,
            segments = outcome.stack,
            mark = mark,
            escapedRoot = outcome.escapedRoot,
            absolute = absolute,
        )
    }
}
