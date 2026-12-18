package io.legado.app.core.feedback

/**
 * 公开书评隔离（NAV-NEG-01，C 级）：只投影白名单字段（评分 / 正文 / 时间），
 * 负反馈痕迹、作者内部标识等字段不进入公开书评 DTO，序列化也不含 feedback 键，防止负反馈泄露到公开书评。
 */

/** 内部书评源：可携带反馈痕迹，仅用于内部，不外泄。 */
data class ReviewSource(
    val rating: Int,
    val body: String,
    val time: Long,
    val author: String,
    val feedback: NegativeFeedbackRecord?,
)

/** 公开书评 DTO：白名单字段封闭，构造后不可附加反馈字段。 */
data class PublicReviewDto(
    val rating: Int,
    val body: String,
    val time: Long,
) {
    companion object {
        /**
         * 白名单键（有序）：公开序列化只允许这三个键出现；
         * 显式 List 固定 rating → body → time 写出次序，序列化结果不依赖集合内部实现或插入序。
         */
        val WHITELIST: List<String> = listOf("rating", "body", "time")
    }
}

object PublicReviewProjector {

    /** 投影：只取白名单字段，反馈痕迹不拷贝进 DTO。 */
    fun project(source: ReviewSource): PublicReviewDto =
        PublicReviewDto(rating = source.rating, body = source.body, time = source.time)

    /**
     * 公开序列化：手工拼装极简 JSON，只写白名单键；feedback / reason / author 等键一律不出现。
     * 白名单 [PublicReviewDto.WHITELIST] 是唯一事实源：写出哪些键、按什么次序，都由它决定。
     */
    fun serialize(dto: PublicReviewDto): String {
        val fields: Map<String, Any> = mapOf(
            "rating" to dto.rating,
            "body" to dto.body,
            "time" to dto.time,
        )
        return PublicReviewDto.WHITELIST.joinToString(prefix = "{", postfix = "}") { key ->
            val value = fields.getValue(key)
            val encoded = when (value) {
                is String -> "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
                else -> value.toString()
            }
            "\"$key\":$encoded"
        }
    }
}
