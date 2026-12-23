package io.legado.app.core.feedback

/**
 * NAV-NEG-01 推荐负反馈三件套内核（纯 JVM，本地隔离，不进公开书评）。
 *
 * 规格落点（§6.6 NAV-NEG-01）：
 *  - 不再推荐 → 选择原因 → 将减少类似推荐；反馈可查看 / 撤销；不泄露到公开书评；
 *  - kill switch：反馈保存失败提示重试；公开书评不残留负反馈痕迹。
 *
 * 分工划界：本件只裁决登记、撤销、生效范围与隔离口径；不写公开书评、不联网、不引平台 API。
 * 推荐流降权、反馈记录持久化与撤销入口由宿主接线层落地。
 *
 * 二阶影响：
 *  - 同一本书同一原因重复登记不重复入册，保留最新时间戳；同一本书换原因以新原因覆盖；
 *  - 撤销只置 revoked 标记并留档，记录可查看，不物理删除；
 *  - 隔离口径常量恒为私有：负反馈数据不得拼进公开书评 / 书摘文案。
 */
enum class NegativeReason(val label: String) {

    /** 不感兴趣。 */
    NOT_INTERESTED("不感兴趣"),

    /** 重复推荐。 */
    REPEATED("重复推荐"),

    /** 分类不符。 */
    WRONG_CATEGORY("分类不符"),

    /** 内容质量低。 */
    LOW_QUALITY("内容质量低"),

    /** 其他原因。 */
    OTHER("其他原因"),
}

/**
 * 一条本地负反馈记录。
 *
 * @param bookKey 书籍稳定键（bookUrl 或书名作者归一值）。
 * @param reason 选择的反馈原因。
 * @param timestamp 登记 / 最近变更时间戳（毫秒）。
 * @param revoked 是否已撤销；撤销后记录留档，不再参与推荐降权。
 */
data class NegativeFeedbackEntry(
    val bookKey: String,
    val reason: NegativeReason,
    val timestamp: Long,
    val revoked: Boolean = false,
)

object NegativeFeedbackPolicy {

    /** 生效范围文案：负反馈后将减少类似推荐。 */
    const val SCOPE_LABEL = "将减少类似推荐"

    /** 反馈保存失败提示：提示重试，不静默吞掉。 */
    const val SAVE_FAILURE_MESSAGE = "反馈未保存，请重试"

    /** 隔离口径：负反馈只存本地，不进公开书评。 */
    const val IS_PRIVATE_TO_REVIEW = true

    /**
     * 登记一条负反馈。
     *  - 空书键原样返回；
     *  - 同一本书旧条目（含旧原因）被新条目覆盖，避免一册多态；
     *  - 其余书籍记录原样保留。
     */
    fun record(
        entries: List<NegativeFeedbackEntry>,
        bookKey: String,
        reason: NegativeReason,
        now: Long,
    ): List<NegativeFeedbackEntry> {
        val key = bookKey.trim()
        if (key.isEmpty()) return entries
        val kept = entries.filterNot { it.bookKey == key }
        return kept + NegativeFeedbackEntry(bookKey = key, reason = reason, timestamp = now)
    }

    /**
     * 撤销某书负反馈：标记 revoked 并刷新时间戳；记录留档供查看。书键为空或无在册条目时原样返回。
     */
    fun revoke(
        entries: List<NegativeFeedbackEntry>,
        bookKey: String,
        now: Long,
    ): List<NegativeFeedbackEntry> {
        val key = bookKey.trim()
        if (key.isEmpty()) return entries
        return entries.map {
            if (it.bookKey == key && !it.revoked) it.copy(revoked = true, timestamp = now) else it
        }
    }

    /** 取某书当前生效（未撤销）的最近一条；无在册或已撤销返回 null。 */
    fun activeFor(entries: List<NegativeFeedbackEntry>, bookKey: String): NegativeFeedbackEntry? =
        entries.lastOrNull { it.bookKey == bookKey.trim() && !it.revoked }

    /** 某书是否仍被负反馈生效中（推荐流据此降权）。 */
    fun isSuppressed(entries: List<NegativeFeedbackEntry>, bookKey: String): Boolean =
        activeFor(entries, bookKey) != null

    /** 已撤销条目是否仍留在册中（可查看口径：撤销不物理删除）。 */
    fun retainedAfterRevoke(entries: List<NegativeFeedbackEntry>, bookKey: String): Boolean =
        entries.any { it.bookKey == bookKey.trim() }
}
