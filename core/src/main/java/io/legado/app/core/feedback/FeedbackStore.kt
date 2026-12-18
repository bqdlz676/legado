package io.legado.app.core.feedback

/**
 * FeedbackStore 纯 JVM 内存端口：记录 / 查看列表 / 撤销（undo）；撤销后同类推荐恢复基线。
 *
 * 幂等口径：同一目标 + 原因 + 类别的重复提交不叠加权重（防「越点越推」）——第二次相同反馈复用旧记录，
 * 不新增条目、不加重惩罚。持久化通过端口注入，默认内存实现成功；测试可注入失败模拟保存失败 kill switch。
 */

/** 持久化结果：成功 / 失败。端口由上层接存储，本内核不碰系统 API。 */
enum class PersistOutcome {
    OK,
    FAILED,
}

/** 持久化端口：默认内存实现始终成功；失败注入由测试/上层提供。 */
fun interface FeedbackPersistence {
    fun persist(record: NegativeFeedbackRecord): PersistOutcome
}

/** 默认内存持久化：恒成功。 */
val MemoryPersistence: FeedbackPersistence = FeedbackPersistence { PersistOutcome.OK }

/**
 * 保存失败三要素文案（kill switch）：原因 + 下一步动作 + 替代方案，附可重试标记。
 * 与 FEED-ERROR-01 同口径：不允许只报错误码或空白提示。
 */
data class FeedbackFailureText(
    val reason: String,
    val nextAction: String,
    val alternative: String,
    val retryable: Boolean,
) {
    /** 三要素是否齐备：原因、动作、替代均非空白串。 */
    val isThreeElementComplete: Boolean
        get() = reason.isNotBlank() && nextAction.isNotBlank() && alternative.isNotBlank()
}

/** 保存结果：成功带记录；失败带三要素文案、可重试标记与待提交记录（已选原因不丢）。 */
sealed interface SaveResult {
    data class Success(val record: NegativeFeedbackRecord) : SaveResult
    data class Failure(
        val text: FeedbackFailureText,
        val pendingRecord: NegativeFeedbackRecord,
    ) : SaveResult
}

/** 撤销结果：撤销成功 / 记录不存在。 */
sealed interface UndoResult {
    data class Undone(val record: NegativeFeedbackRecord) : UndoResult
    data class NotFound(val recordId: String) : UndoResult
}

/** 反馈存储端口：记录、列表、撤销、按 id 查询。 */
interface FeedbackStore {
    fun save(record: NegativeFeedbackRecord): SaveResult
    fun list(): List<NegativeFeedbackRecord>
    fun undo(recordId: String): UndoResult
    fun get(recordId: String): NegativeFeedbackRecord?
}

/**
 * 内存反馈存储（纯 JVM，对外返回不可变快照）。
 * @param persistence 持久化端口；注入失败可演练保存失败 kill switch。
 */
class InMemoryFeedbackStore(
    private val persistence: FeedbackPersistence = MemoryPersistence,
) : FeedbackStore {

    private val records = LinkedHashMap<String, NegativeFeedbackRecord>()

    override fun save(record: NegativeFeedbackRecord): SaveResult {
        // 幂等键：目标 + 原因 + 类别；已存在同键生效记录则复用，不叠加、不新增。
        val existing = records.values.firstOrNull {
            it.status == FeedbackStatus.ACTIVE && sameFeedback(it, record)
        }
        if (existing != null) return SaveResult.Success(existing)

        return when (persistence.persist(record)) {
            PersistOutcome.FAILED -> SaveResult.Failure(
                text = failureText(),
                pendingRecord = record,
            )
            PersistOutcome.OK -> {
                records[record.id] = record
                SaveResult.Success(record)
            }
        }
    }

    override fun list(): List<NegativeFeedbackRecord> = records.values.toList()

    override fun get(recordId: String): NegativeFeedbackRecord? = records[recordId.trim()]

    override fun undo(recordId: String): UndoResult {
        val key = recordId.trim()
        val current = records[key] ?: return UndoResult.NotFound(key)
        val revoked = current.copy(status = FeedbackStatus.REVOKED)
        records[key] = revoked
        return UndoResult.Undone(revoked)
    }

    /** 幂等判同：同一目标、同一原因、同一类别视为重复提交。 */
    private fun sameFeedback(a: NegativeFeedbackRecord, b: NegativeFeedbackRecord): Boolean =
        a.targetId == b.targetId && a.reason == b.reason && a.category == b.category

    /** kill switch 失败文案：三要素齐备、可重试；未保存前推荐列表保持原样。 */
    private fun failureText(): FeedbackFailureText = FeedbackFailureText(
        reason = "反馈保存失败，本次选择尚未生效",
        nextAction = "请点击重试再次提交所选原因",
        alternative = "可稍后再试；未保存前推荐列表保持原样，不受影响",
        retryable = true,
    )
}
