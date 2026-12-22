package io.legado.app.help.feedback

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import io.legado.app.core.feedback.NegativeFeedbackEntry
import io.legado.app.core.feedback.NegativeFeedbackPolicy
import io.legado.app.core.feedback.NegativeReason
import io.legado.app.utils.getPrefString
import io.legado.app.utils.putPrefString

/**
 * NAV-NEG-01 负反馈 · 本地持久化与降权消费接线件（app 侧，内核裁决不落地本件）。
 *
 * 分工划界：
 *  - 登记覆盖 / 撤销留档 / 生效判定归 core [NegativeFeedbackPolicy]；本件只做 SP 序列化、
 *    内存态缓存与推荐流过滤；不联网、不写公开书评、不引平台 API。
 *  - 持久化键为负反馈本地册专用；与书评 / 草稿既有键隔离，不拼进公开文案。
 *  - 落盘失败不静默吞掉：内存态保留，[lastSaveError] 回内核失败文案，供宿主提示重试。
 *
 * 二阶影响：
 *  - 撤销条目留档不物理删除，后续做反馈历史查看可直接读本册；
 *  - 同一本书旧条目换原因由内核覆盖，本件序列化只存最新一条；
 *  - 推荐流过滤按生效（未撤销）判定，已撤销条目不再参与降权。
 */
object NegativeFeedbackStore {

    /** 本地负反馈册 SP 键；只存本地，不进公开书评。 */
    private const val PREF_KEY_NEGATIVE_FEEDBACK = "negativeFeedback"

    private val gson by lazy { Gson() }

    /** 内存态缓存；null 表示尚未从 SP 装载。 */
    private var entries: List<NegativeFeedbackEntry>? = null

    /** 最近一次落盘失败文案；成功置空。未保存出过错为 null。 */
    @Volatile
    var lastSaveError: String? = null
        private set

    /** 从 SP 装载册；坏值 / 解析失败回落空册，不让整屏崩在反馈链上。 */
    fun load(context: Context): List<NegativeFeedbackEntry> {
        entries?.let { return it }
        val restored = runCatching {
            val raw = context.getPrefString(PREF_KEY_NEGATIVE_FEEDBACK).orEmpty()
            if (raw.isBlank()) emptyList() else decode(raw)
        }.getOrElse { emptyList() }
        entries = restored
        return restored
    }

    /** 登记一条负反馈：同书旧条目由内核覆盖，其余保留；落盘后回当前册。 */
    fun record(
        context: Context,
        bookKey: String,
        reason: NegativeReason,
        now: Long,
    ): List<NegativeFeedbackEntry> {
        val next = NegativeFeedbackPolicy.record(load(context), bookKey, reason, now)
        entries = next
        persist(context)
        return next
    }

    /** 撤销某书负反馈：标记 revoked 并留档；无在册条目原样返回。 */
    fun revoke(context: Context, bookKey: String, now: Long): List<NegativeFeedbackEntry> {
        val next = NegativeFeedbackPolicy.revoke(load(context), bookKey, now)
        entries = next
        persist(context)
        return next
    }

    /** 取某书当前生效（未撤销）条目；无在册或已撤销返回 null。 */
    fun activeFor(context: Context, bookKey: String): NegativeFeedbackEntry? =
        NegativeFeedbackPolicy.activeFor(load(context), bookKey)

    /** 某书是否仍被负反馈生效中（推荐流据此降权）。 */
    fun isSuppressed(context: Context, bookKey: String): Boolean =
        NegativeFeedbackPolicy.isSuppressed(load(context), bookKey)

    /** 已撤销条目是否仍留档（反馈历史查看口径）。 */
    fun retainedAfterRevoke(context: Context, bookKey: String): Boolean =
        NegativeFeedbackPolicy.retainedAfterRevoke(load(context), bookKey)

    /**
     * 推荐流降权消费：过滤掉生效中被负反馈的条目。
     *
     * @param items 推荐流候选；类型由宿主给定，本件不碰书籍实体。
     * @param keyOf 条目 → 稳定书键（bookUrl 或书名作者归一值）。
     */
    fun <T> filterSuppressed(
        context: Context,
        items: List<T>,
        keyOf: (T) -> String,
    ): List<T> = items.filterNot { isSuppressed(context, keyOf(it)) }

    /** 序列化当前册；失败保留内存态并回内核失败文案。 */
    private fun persist(context: Context) {
        val current = entries.orEmpty()
        val dtos = current.map {
            NegativeFeedbackDto(
                bookKey = it.bookKey,
                reason = it.reason.name,
                timestamp = it.timestamp,
                revoked = it.revoked,
            )
        }
        val saved = runCatching { gson.toJson(dtos) }.getOrNull()
        if (saved == null) {
            lastSaveError = NegativeFeedbackPolicy.SAVE_FAILURE_MESSAGE
            return
        }
        lastSaveError = runCatching {
            context.putPrefString(PREF_KEY_NEGATIVE_FEEDBACK, saved)
            null
        }.getOrElse { NegativeFeedbackPolicy.SAVE_FAILURE_MESSAGE }
    }

    private fun decode(raw: String): List<NegativeFeedbackEntry> {
        val type = object : TypeToken<List<NegativeFeedbackDto>>() {}.type
        // runCatching 的 R 无法从平台类型 fromJson(Type) 反推，显式给 R 并用可空收口（Gson 遇 null 返 null）。
        val dtos: List<NegativeFeedbackDto> = runCatching<List<NegativeFeedbackDto>?> {
            gson.fromJson(raw, type)
        }.getOrNull().orEmpty()
        return dtos.mapNotNull { dto ->
            val reason = runCatching { NegativeReason.valueOf(dto.reason) }.getOrNull()
                ?: return@mapNotNull null
            NegativeFeedbackEntry(
                bookKey = dto.bookKey,
                reason = reason,
                timestamp = dto.timestamp,
                revoked = dto.revoked,
            )
        }
    }

    /** 负反馈条目 JSON 传输结构；缺字段逐条兜底，取不到合法原因的条目丢弃。 */
    internal data class NegativeFeedbackDto(
        val bookKey: String = "",
        val reason: String = "",
        val timestamp: Long = 0L,
        val revoked: Boolean = false,
    )
}
