package io.legado.app.core.a2.urix2

/**
 * URL 解析留痕分支（纯 JVM 内核，零平台依赖）。
 * 为什么每个分支都落成枚举而不是布尔：上层统计包要按支路对账，布尔会把
 * 「猜出来的 scheme」和「越界被钳的端口」混在同一个标记里，事后无法收口。
 */
enum class UriFlag {
    /** 输入完整、各段可直接采信。 */
    NORMAL,

    /** 输入缺 scheme，按惯例补 http 后再解；补的 scheme 不能当原始事实上报。 */
    ASSUMED_SCHEME,

    /** 端口越界被钳到合法区间；钳后端口是近似值，不能回写给原始配置。 */
    CLAMPED_PORT,

    /** 空串 / 纯空白 / 主机缺失 / 端口不可解析：整条判无效，各段给空基线。 */
    INVALID,
}

/**
 * 一次 URL 拆解的不可变结果。
 * @param scheme 协议段；[UriFlag.INVALID] 时为空串。
 * @param host 主机段原样保留大小写，归一交给 Normalize 件。
 * @param port 显式端口；未给端口时为 -1，非法结果亦为 -1。
 * @param path 路径段原文（含前导斜杠），未折叠点段。
 * @param query 查询段原文（不含前导 `?`），未排序。
 * @param pathSegments 路径按 `/` 切分后的非空段，供平均段数统计。
 * @param flag 留痕分支，优先序 INVALID > CLAMPED_PORT > ASSUMED_SCHEME > NORMAL。
 */
data class UriParts(
    val scheme: String,
    val host: String,
    val port: Int,
    val path: String,
    val query: String,
    val pathSegments: List<String>,
    val flag: UriFlag,
) {

    companion object {
        /** 空基线：无效输入也返回一帧可拆字段的数据，避免下游对 null 拆字段。 */
        val Empty: UriParts = UriParts("", "", -1, "", "", emptyList(), UriFlag.INVALID)
    }
}

/**
 * URL 拆解器：scheme / host / port / path / query 五段切分，只做切分不做归一。
 * 为什么把归一留在另一件：切分要忠实于原文（留痕），归一会改写字段；两件职责分开，
 * 统计才能区分「原文长这样」和「归一后长这样」。
 */
object UriParser {

    private const val DEFAULT_SCHEME = "http"
    private const val MIN_PORT = 1
    private const val MAX_PORT = 65535

    /**
     * 解析一条原始输入。
     * @param raw 原始 URL；null 与纯空白判 [UriFlag.INVALID]。
     */
    fun parse(raw: String?): UriParts {
        if (raw == null || raw.isBlank()) return UriParts.Empty
        val trimmed = raw.trim()

        var scheme: String
        var rest: String
        var assumed = false
        val schemeSep = trimmed.indexOf("://")
        if (schemeSep < 0) {
            // 缺 scheme 是用户粘贴域名时的常态；补 http 能把后续切分跑完，
            // 但必须标 assumed，让上层知道协议是猜的。
            scheme = DEFAULT_SCHEME
            rest = trimmed
            assumed = true
        } else {
            scheme = trimmed.substring(0, schemeSep)
            rest = trimmed.substring(schemeSep + 3)
            if (scheme.isBlank()) return UriParts.Empty
        }

        // Authority 与路径以第一个 `/` 分界；查询以 `?` 分界。
        val queryAt = rest.indexOf('?')
        val query = if (queryAt >= 0) rest.substring(queryAt + 1) else ""
        val authorityAndPath = if (queryAt >= 0) rest.substring(0, queryAt) else rest

        val slashAt = authorityAndPath.indexOf('/')
        val authority = if (slashAt >= 0) authorityAndPath.substring(0, slashAt) else authorityAndPath
        val path = if (slashAt >= 0) authorityAndPath.substring(slashAt) else ""

        if (authority.isBlank()) return UriParts.Empty

        // userinfo 形如 user@host：白名单与限流只认主机段，用户信息不参与比对，剥掉。
        val atAt = authority.lastIndexOf('@')
        val hostPort = if (atAt >= 0) authority.substring(atAt + 1) else authority

        val colonAt = hostPort.lastIndexOf(':')
        val host = if (colonAt >= 0) hostPort.substring(0, colonAt) else hostPort
        if (host.isBlank()) return UriParts.Empty

        val portResult = if (colonAt >= 0) parsePort(hostPort.substring(colonAt + 1)) else PortResult(-1, false, false)
        if (portResult.invalid) return UriParts.Empty

        val segments = path.split('/').filter { it.isNotEmpty() }
        val flag = when {
            portResult.clamped -> UriFlag.CLAMPED_PORT
            assumed -> UriFlag.ASSUMED_SCHEME
            else -> UriFlag.NORMAL
        }
        return UriParts(scheme, host, portResult.port, path, query, segments, flag)
    }

    private data class PortResult(val port: Int, val clamped: Boolean, val invalid: Boolean)

    private fun parsePort(rawPort: String): PortResult {
        if (rawPort.isBlank()) return PortResult(-1, false, true)
        val number = rawPort.toIntOrNull() ?: return PortResult(-1, false, true)
        if (number in MIN_PORT..MAX_PORT) return PortResult(number, false, false)
        // 越界不直接丢弃：钳到最近边界仍给一个可用端口，标 clamped 留痕；
        // 不可解析才判无效，避免一个脏端口拖垮整条 URL 的其余段。
        val clamped = when {
            number < MIN_PORT -> MIN_PORT
            else -> MAX_PORT
        }
        return PortResult(clamped, true, false)
    }
}
