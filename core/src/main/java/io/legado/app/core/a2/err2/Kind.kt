package io.legado.app.core.a2.err2

/**
 * 错误六分类。UNKNOWN 是兜底类别：关键词表判不出时落此类别，原消息原样保留，
 * 交由文案层回显，内核不替用户猜成因。
 */
enum class ErrorCategory(val label: String) {
    NETWORK("网络"),
    PARSE("解析"),
    ENCODING("编码"),
    PERMISSION("权限"),
    STORAGE("存储"),
    UNKNOWN("未知"),
}

/**
 * 一条已分类错误。[message] 始终保留原始文本：分类只用于选文案与统计，
 * 不改写、不截断原消息，保证事后排查能回到线索。
 */
data class ClassifiedError(
    val category: ErrorCategory,
    val message: String,
)

/**
 * 错误分类器：按异常消息关键词映射到六类。
 * 关键词表是唯一判定依据，表外一律 UNKNOWN，不引入异常类型或堆栈推断——
 * 跨来源的异常类名不稳，消息文本反而是各来源都会带的公共面。
 */
object ErrorKind {

    /** 分类表版本号：文案与统计对账时据此确认命中的是哪一版口径，改表须升版本。 */
    const val TABLE_VERSION: String = "err2-kind-table-v1"

    /**
     * 规则按优先级排序，先命中先归类。为什么定序：编码与解析都可能见到相近的词，
     * 编码关键词更窄更确定，故排在解析之前；权限词先于网络，避免 "denied" 被连接词抢走；
     * 存储落最后兜底，承接文件/磁盘类线索而不抢占网络词。
     */
    private val rules: List<Pair<ErrorCategory, List<String>>> = listOf(
        ErrorCategory.ENCODING to listOf(
            "encoding", "charset", "utf-8", "utf-16", "unicode", "编码", "字符集"
        ),
        ErrorCategory.PERMISSION to listOf(
            "permission", "denied", "forbidden", "unauthorized", "权限", "拒绝访问"
        ),
        ErrorCategory.NETWORK to listOf(
            "network", "connection", "timeout", "socket", "dns", "unreachable",
            "refused", "reset", "connect", "http", "url", "reach", "网络", "连接"
        ),
        ErrorCategory.PARSE to listOf(
            "parse", "format", "syntax", "malformed", "html", "格式", "解析"
        ),
        ErrorCategory.STORAGE to listOf(
            "storage", "file", "disk", "directory", "not found", "read", "write",
            "media", "文件", "磁盘"
        ),
    )

    /**
     * 分类入口。null 或空白消息落 UNKNOWN 并保留原文本（空串）；
     * 匹配不区分大小写，中文关键词按原样子串命中。
     */
    fun classify(message: String?): ClassifiedError {
        val original = message ?: ""
        val haystack = original.lowercase()
        for ((category, keywords) in rules) {
            for (keyword in keywords) {
                if (haystack.contains(keyword.lowercase())) {
                    return ClassifiedError(category, original)
                }
            }
        }
        return ClassifiedError(ErrorCategory.UNKNOWN, original)
    }

    /** 表内关键词总数：供统计与测试对账表规模，不参与判定。 */
    fun tableSize(): Int = rules.sumOf { it.second.size }
}
