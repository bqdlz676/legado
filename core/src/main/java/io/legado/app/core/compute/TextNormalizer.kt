package io.legado.app.core.compute

/**
 * Compute 类接口（纯计算）。
 *
 * 归属理由：输入一个字符串、输出一个规整后的字符串，无状态、不读平台 API、
 * 零 android import——别人拿走一个 jar 就能在纯 JVM 里调用，符合规范 §1.1
 * 「纯函数是最彻底的可拆」。副作用（读配置、读资源）一律不许进本接口。
 */
interface TextNormalizer {
    /** 把连续空白折叠为单个空格并去掉首尾空白；空输入返回空串。 */
    fun normalize(raw: String): String
}

/**
 * 默认纯函数实现：只做空白规整，不触碰任何 Android 上下文。
 * 需要别的规整规则就另写实现替换；本类不持有平台依赖。
 */
class DefaultTextNormalizer : TextNormalizer {
    override fun normalize(raw: String): String =
        raw.trim().replace(Regex("\\s+"), " ")
}
