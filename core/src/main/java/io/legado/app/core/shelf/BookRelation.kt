package io.legado.app.core.shelf

/**
 * READ-SHELF-01 书架关系三分内核（正在读 / 稍后再读 / 追更）。
 *
 * 规格落点（落文3.0-总规格-融合定稿-20261218.md §6.3 READ-SHELF-01）：
 * 书架=正在读、稍后再读、追更（连载更新提醒）；操作后 toast 反馈；不混为一个收藏动作；
 * 不产生重复书目或丢进度。断言：同一本书三态互转不重复、不丢进度；状态写失败回滚上一态并提示。
 *
 * 为什么是纯内核而不是直接改 Book 实体：
 * Book 实体的 `type`（书型）与 `group`（分组）是旧口径，三分关系是旁路状态；本件先用独立
 * 持久化键承载（不破坏旧数据），上层接线时把 [BookRelationStore] 接到 SharedPreferences /
 * 本地表即可。内核不碰 IO、不碰 Android 类，保证可纯 JVM 单测。
 *
 * 二阶影响：
 *  - 三分态与分组并存：同一本书只属于一个关系态，书架分组展示时按关系态出列，不复制卡片；
 *  - 进度保留：关系互转不重置阅读进度，进度由上层 Book 记录，本件只持有进度快照用于回滚校验；
 *  - 写失败：存储层抛错时回滚上一态，不把失败态留在库里（kill switch：状态写失败回滚上一态并提示）。
 */
enum class BookRelation {

    /** 正在读：当前主读队列。 */
    READING,

    /** 稍后再读：暂缓，不进入追更提醒。 */
    BACKLOG,

    /** 追更：连载作品，更新时提醒。 */
    FOLLOW_UP;

    /** 关系态的中文反馈文案（toast 正文，不含动作前缀）。 */
    val feedbackLabel: String
        get() = when (this) {
            READING -> "已加入正在读"
            BACKLOG -> "已加入稍后再读"
            FOLLOW_UP -> "已加入追更"
        }
}

/**
 * 一条关系态记录。
 *
 * @param bookKey 书目稳定键（书名+作者+书源等构成，上层保证唯一）。
 * @param relation 三分关系态。
 * @param progressRatio 进度快照 0..1；null 表示沿用既有进度，不重置。
 * @param updatedAt 最近一次关系切换的 epoch 毫秒。
 */
data class RelationAssignment(
    val bookKey: String,
    val relation: BookRelation,
    val progressRatio: Float?,
    val updatedAt: Long,
)

/** 一次关系切换的裁决结果。 */
sealed interface RelationTransition {

    /** 状态发生了变化：[old] → [new]，落库记录为 [assignment]。 */
    data class Changed(
        val old: BookRelation?,
        val new: BookRelation,
        val assignment: RelationAssignment,
    ) : RelationTransition

    /** 目标态与既有态相同：不重复入库，反馈沿用既有记录。 */
    data class Unchanged(val assignment: RelationAssignment) : RelationTransition

    /** 写库失败：已回滚到 [previous]，[attempted] 为未能写入的目标态；上层须提示重试。 */
    data class RolledBack(
        val previous: RelationAssignment?,
        val attempted: BookRelation,
    ) : RelationTransition
}

/**
 * 关系态持久化契约。
 *
 * 上层实现接 SharedPreferences（JSON 存 map）或本地表；纯内核默认 [MemoryBookRelationStore]
 * 仅用于单测与进程内兜底。实现必须保证：同一 [bookKey] 只有一条记录（互转即移动，不复制）。
 */
interface BookRelationStore {

    /** 取既有记录；无记录返回 null。 */
    fun get(bookKey: String): RelationAssignment?

    /**
     * 写入目标态。
     * @param bookKey 书目键。
     * @param relation 目标关系态。
     * @param progressRatio 进度快照；null 表示保留既有进度。
     * @param now epoch 毫秒（注入时钟，便于单测）。
     * @throws Exception 持久化失败时抛出；调用方据此走回滚分支。
     */
    @Throws(Exception::class)
    fun put(
        bookKey: String,
        relation: BookRelation,
        progressRatio: Float?,
        now: Long,
    ): RelationAssignment

    /** 移除一条记录（取消关系）。 */
    fun remove(bookKey: String)
}

/**
 * 三分关系裁决策略：去重、进度保留、互转规则、写失败回滚都收口在这里，供 store 与测试共用。
 */
object BookRelationPolicy {

    /**
     * 裁决一次切换。
     *
     * 规则：
     *  1. 既有记录为空 → 新建；
     *  2. 目标态与既有态相同 → [RelationTransition.Unchanged]，不重复写；
     *  3. 不同态 → [RelationTransition.Changed]，进度为 null 时沿用既有进度；
     *  4. store 抛异常 → [RelationTransition.RolledBack]，旧记录不动。
     */
    fun transition(
        store: BookRelationStore,
        bookKey: String,
        relation: BookRelation,
        progressRatio: Float?,
        now: Long,
    ): RelationTransition {
        val previous = store.get(bookKey)
        if (previous != null && previous.relation == relation) {
            return RelationTransition.Unchanged(previous)
        }
        val keptProgress = progressRatio ?: previous?.progressRatio
        return try {
            val saved = store.put(bookKey, relation, keptProgress, now)
            RelationTransition.Changed(previous?.relation, relation, saved)
        } catch (e: Exception) {
            // 写失败：store 实现不得半写；这里回滚口径由调用方核对旧记录未被改动。
            RelationTransition.RolledBack(previous, relation)
        }
    }

    /** 进度是否被保留：互转后进度快照应等于既有进度（未被重置为 null）。 */
    fun preservesProgress(previous: RelationAssignment?, saved: RelationAssignment): Boolean {
        if (previous == null) return true
        return saved.progressRatio == previous.progressRatio
    }
}

/**
 * 进程内默认实现：同步 `LinkedHashMap`，保证同键单条记录。
 * 仅作兜底与测试；正式持久化由上层接 SP / 数据表。
 */
class MemoryBookRelationStore : BookRelationStore {

    private val lock = Any()
    private val records = LinkedHashMap<String, RelationAssignment>()

    override fun get(bookKey: String): RelationAssignment? = synchronized(lock) {
        records[bookKey]
    }

    override fun put(
        bookKey: String,
        relation: BookRelation,
        progressRatio: Float?,
        now: Long,
    ): RelationAssignment = synchronized(lock) {
        val assignment = RelationAssignment(bookKey, relation, progressRatio, now)
        records[bookKey] = assignment
        assignment
    }

    override fun remove(bookKey: String) {
        synchronized(lock) { records.remove(bookKey) }
    }

    /** 测试/兜底用：当前记录条数（去重校验）。 */
    fun size(): Int = synchronized(lock) { records.size }
}
