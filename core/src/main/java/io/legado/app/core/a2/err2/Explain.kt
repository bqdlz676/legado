package io.legado.app.core.a2.err2

/**
 * 用户可读解释。[headline] 一句话定性，[action] 给下一步可做的动作；
 * [fallback] 仅在未分类时回显原始消息，已分类条目该字段恒为空串。
 */
data class Explanation(
    val category: ErrorCategory,
    val headline: String,
    val action: String,
    val fallback: String,
)

/**
 * 错误文案层：把分类结果翻成用户能懂的短句与建议动作。
 * 文案不落技术栈名——读者是拿到书的人，不需要知道底层用了什么平台或库；
 * 动作只写用户能直接做的事，不暴露实现细节。
 */
object ErrorExplain {

    /** 每类一对：定性短句 + 建议动作。键为分类，避免文案散落在判定分支里。 */
    private val copy: Map<ErrorCategory, Pair<String, String>> = mapOf(
        ErrorCategory.NETWORK to Pair(
            "网络连接没能建立，或传输中途断开",
            "检查网络后重试；若反复出现，可稍后再试"
        ),
        ErrorCategory.PARSE to Pair(
            "内容的组织形式与预期不符，没能读取",
            "检查内容来源是否完整，换一章或重新导入"
        ),
        ErrorCategory.ENCODING to Pair(
            "文字的编码方式无法识别",
            "更换编码方式后重试；仍异常则更换来源"
        ),
        ErrorCategory.PERMISSION to Pair(
            "当前没有访问所需内容的权限",
            "确认账号权限或重新授权后再试"
        ),
        ErrorCategory.STORAGE to Pair(
            "本地文件的读取或写入失败",
            "检查存储空间与文件是否仍存在，然后重试"
        ),
        ErrorCategory.UNKNOWN to Pair(
            "出现一个暂时未能归类的问题",
            "记下提示内容后重试；多次出现可反馈给维护方"
        ),
    )

    /** 从已分类错误取解释；UNKNOWN 时把原消息放进 [Explanation.fallback] 供上层原文展示。 */
    fun explain(error: ClassifiedError): Explanation {
        val (headline, action) = copy.getValue(error.category)
        val fallback = if (error.category == ErrorCategory.UNKNOWN) error.message else ""
        return Explanation(error.category, headline, action, fallback)
    }

    /** 消息直入口：先分类再解释，省去上层先取分类的一步。 */
    fun explainMessage(message: String?): Explanation = explain(ErrorKind.classify(message))
}
