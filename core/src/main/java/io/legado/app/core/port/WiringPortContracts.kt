package io.legado.app.core.port

/**
 * 接线端口契约三件：批量持久化 / 朗读 / 音频焦点（纯 JVM，副作用端口，实现可换）。
 *
 * 为什么收拢在一件：三件都是「功能内核不直绑平台能力、经端口注入可换实现」的同型
 * 接缝；生产实现由接线层接平台能力，测试实现用本件同文件内的内存假实现装配。
 * 本件只描述能力语义与纯数据回执，不引用任何平台包、不起线程、不持有平台句柄。
 *
 * 分工：[KeyValueStorePort] 已覆盖单键字符串读写；[PersistencePort] 只补批量事务、
 * 前缀列举、递增版本号与并发冲突。三端口方法总数收口在 6–12 个，不留「以后可能用」
 * 的薄皮接口。失败 / 越界 / 空闲一律落 sealed 分型，禁抛异常穿透、禁 `null` 兜底。
 */

// ── 一、批量事务持久化端口 ──

/**
 * 批量事务持久化端口（副作用端口，实现可换）。
 *
 * 谁消费：`core/backup/BackupSegmenter.kt`（整批条目回写与回包校验读回，需事务
 * 全成或全回滚）；`core/dict/VocabReviewScheduler.kt`（复习计划批量回写 / 队列
 * 加载，需版本号挡旧计划覆盖）；`core/session/ReadingSessionSnapshot.kt`（快照
 * 落库恢复，需按前缀列历史会话）。
 *
 * 边界：不做单键读写（归 [KeyValueStorePort]）、不做订阅、不做跨端同步；空批 /
 * 空键 / 版本不符 / 注入失败全部落 [PersistenceCommit] 分型，不抛异常。
 */
interface PersistencePort {

    /** 批量读：按入参键回读存在的条目（带版本号）；不存在的键不补默认值，顺序随入参。 */
    fun load(keys: List<String>): List<StoredEntry>

    /**
     * 批量事务提交：整批 [Mutation] 要么全成、要么全回滚；成功每条版本号 +1。
     *
     * @param expectedVersions 乐观锁期望版本：现存键须等于当前版本，新键期望 0；
     *   未登记的键不校验。不符落 [PersistenceCommit.Conflict]。
     */
    fun commit(mutations: List<Mutation>, expectedVersions: Map<String, Long>): PersistenceCommit

    /** 按键前缀列举现存键；空前缀列全部；无命中返回空列表。 */
    fun listPrefix(prefix: String): List<String>
}

/** 一条待写入的键值变更（不可变纯数据；删除归上层单键端口，本件只做 upsert）。 */
data class Mutation(val key: String, val value: String)

/** 一条已存条目：值 + 递增版本号；版本号随成功提交 +1，溢出按长整型算术回绕。 */
data class StoredEntry(val key: String, val value: String, val version: Long)

/** 批量提交结果封闭分型：成功 / 并发冲突 / 非法批量 / 事务失败回滚。 */
sealed interface PersistenceCommit {

    /** 整批落库成功；[newVersions] 为每条键提交后的新版本号。 */
    data class Committed(val newVersions: Map<String, Long>) : PersistenceCommit

    /** 并发写冲突：[conflictingKeys] 为期望版本不符的键；整批回滚，未落半条。 */
    data class Conflict(val conflictingKeys: List<String>, val reason: String) : PersistenceCommit

    /** 非法批量：空批或含空键；整批拒绝，原因见 [reason]。 */
    data class InvalidBatch(val reason: String) : PersistenceCommit

    /** 事务中途失败（含注入的落盘故障）：整批回滚；[reason] 不带平台异常对象。 */
    data class WriteFailed(val reason: String) : PersistenceCommit
}

/**
 * 内存假实现：内存哈希表 + 可注入的事务失败 / 冲突夹具，供内核单测装配。
 * 同步表防并发读写撕裂；不落盘，测试结束随实例回收。
 */
class InMemoryPersistence : PersistencePort {

    private val table: MutableMap<String, StoredEntry> =
        java.util.Collections.synchronizedMap(LinkedHashMap())

    /** 测试缝：置 `true` 后下一次 [commit] 模拟事务中途失败，整体回滚、不落一条。 */
    var failNextCommit: Boolean = false

    /** 注入失败的可读原因；不携带平台异常对象。 */
    var injectedFailureReason: String = "injected transaction failure"

    /** 测试缝：直接种一条指定版本的条目，供回绕 / 冲突夹具收口；空键忽略。 */
    fun seed(key: String, value: String, version: Long) {
        if (key.isEmpty()) return
        table[key] = StoredEntry(key, value, version)
    }

    override fun load(keys: List<String>): List<StoredEntry> = synchronized(table) {
        keys.mapNotNull { table[it] }
    }

    override fun listPrefix(prefix: String): List<String> = synchronized(table) {
        table.keys.filter { it.startsWith(prefix) }.sorted()
    }

    override fun commit(
        mutations: List<Mutation>,
        expectedVersions: Map<String, Long>,
    ): PersistenceCommit {
        if (mutations.isEmpty()) {
            return PersistenceCommit.InvalidBatch("空批量提交：无条目可写，整体不落库")
        }
        val blank = mutations.firstOrNull { it.key.isEmpty() }
        if (blank != null) {
            return PersistenceCommit.InvalidBatch("条目含空键，整批拒绝（键序号 ${mutations.indexOf(blank)}）")
        }

        val conflicts = mutations.filter { m ->
            val expected = expectedVersions[m.key] ?: return@filter false
            val actual = table[m.key]?.version ?: 0L
            expected != actual
        }.map { it.key }
        if (conflicts.isNotEmpty()) {
            return PersistenceCommit.Conflict(conflicts, "期望版本号与现存版本不符，整批回滚")
        }

        if (failNextCommit) {
            failNextCommit = false
            return PersistenceCommit.WriteFailed(injectedFailureReason)
        }

        val newVersions = LinkedHashMap<String, Long>()
        synchronized(table) {
            for (m in mutations) {
                val previous = table[m.key]?.version ?: 0L
                // 版本号到顶后回绕到 0（非 JVM 长整型自然溢出到 MIN_VALUE）；回绕口径由单测钉死。
                val next = if (previous == Long.MAX_VALUE) 0L else previous + 1L
                table[m.key] = StoredEntry(m.key, m.value, next)
                newVersions[m.key] = next
            }
        }
        return PersistenceCommit.Committed(newVersions)
    }
}

// ── 二、朗读端口 ──

/**
 * 朗读端口（副作用端口，实现可换）。
 *
 * 谁消费：`core/voice/SpeechChunkPlanner.kt`（切块序列按序入队，需排队、倍率、
 * 可中断恢复、纯数据进度回执）；`core/session/ReadingSessionSnapshot.kt`（v2
 * 快照带朗读进度字段，回执回写会话记忆，断点续读）。
 *
 * 边界：不产文本切块（归断句规划内核）、不读系统音量；进度与失败以纯数据回执
 * 表达，回调只接无平台对象的函数类型。
 */
interface TtsPort {

    /**
     * 把文本片段排入朗读队列；倍率越界 / 空文本落 [TtsDispatch] 失败分型。
     * 合法倍率区间见 [FakeTts.RATE_MIN]..[FakeTts.RATE_MAX] 兜底口径。
     */
    fun enqueue(segment: SpeechSegment, rate: Double): TtsDispatch

    /** 中断当前朗读；本就空闲落 [TtsControlResult.Idle]，不抛异常。 */
    fun pause(): TtsControlResult

    /** 从暂停 / 中断处恢复；从未开始过落 [TtsControlResult.Idle]。 */
    fun resume(): TtsControlResult

    /** 挂接进度回执槽；队列状态变化以 [TtsProgress] 纯数据回调。 */
    fun setProgressSink(sink: (TtsProgress) -> Unit)
}

/** 待朗读片段纯数据描述；不携带平台语音句柄。 */
data class SpeechSegment(
    /** 片段序号：排队顺序即朗读顺序，从 0 起。 */
    val seq: Int,
    /** 片段文本；空串 / 全空白由 [TtsPort.enqueue] 拒收。 */
    val text: String,
    /** 在原章节正文里的起始字符下标，供高亮与断点回写。 */
    val sourceStart: Int,
)

/** 朗读进度回执纯数据；状态与失败分类枚举化，不夹带平台对象。 */
data class TtsProgress(
    val segmentSeq: Int,
    val charOffset: Int,
    val state: SpeechState,
    val failure: TtsFailure? = null,
)

/** 队列 / 播放状态机：入队 → 朗读 → 完成；暂停与失败为旁路态。 */
enum class SpeechState {
    /** 已入队，尚未开始朗读。 */
    QUEUED,
    /** 正在朗读。 */
    SPEAKING,
    /** 被中断 / 主动暂停，停在偏移处可恢复。 */
    PAUSED,
    /** 片段朗读完成。 */
    DONE,
    /** 朗读失败；失败分类见 [TtsProgress.failure]。 */
    FAILED,
}

/** 朗读失败分类封闭枚举；新增原因只扩枚举，不改端口签名。 */
enum class TtsFailure {
    /** 语音合成失败（文本无法被合成为语音）。 */
    SYNTHESIS_ERROR,
    /** 音频输出不可用（播放通道被占用或不可打开）。 */
    OUTPUT_UNAVAILABLE,
    /** 朗读被外部打断后未能继续，须上层决定重排或放弃。 */
    INTERRUPTED,
}

/** 入队结果封闭分型：接收 / 空文本拒收 / 倍率越界拒收。 */
sealed interface TtsDispatch {

    /** 入队成功；[queueIndex] 为入队前队列长度，即本次片段排队序号。 */
    data class Accepted(val queueIndex: Int) : TtsDispatch

    /** 空文本 / 全空白拒收：无可朗读内容，不进队列。 */
    data class RejectedEmptyText(val reason: String) : TtsDispatch

    /** 语速倍率越界拒收：[rate] 为请求值，合法区间见端口常量表。 */
    data class RejectedRateOutOfRange(val rate: Double, val reason: String) : TtsDispatch
}

/** 中断 / 恢复控制结果封闭分型；空闲动作落 [Idle]，不假装产生了暂停或恢复。 */
sealed interface TtsControlResult {

    /** 已暂停，停在当前偏移，可经 [TtsPort.resume] 恢复。 */
    data object Paused : TtsControlResult

    /** 已从暂停 / 中断处恢复朗读。 */
    data object Resumed : TtsControlResult

    /** 本就空闲：没有在朗读的片段，暂停 / 恢复均为空操作。 */
    data object Idle : TtsControlResult
}

/**
 * 内存假实现：队列 + 脚本化进度回执，按固定脚本产出排队 / 朗读 / 暂停 / 完成 /
 * 失败回执，供单测确定性推演；不起真线程、不读时钟，播放时序归生产实现。
 */
class FakeTts : TtsPort {

    private val queue: MutableList<SpeechSegment> = mutableListOf()
    private var sink: ((TtsProgress) -> Unit)? = null
    private var currentSeq: Int = -1
    private var currentOffset: Int = 0

    /** 最近一次入队装配的倍率；越界拒收时不更新。 */
    var lastRate: Double = Double.NaN
        private set

    override fun enqueue(segment: SpeechSegment, rate: Double): TtsDispatch {
        if (segment.text.isEmpty() || segment.text.isBlank()) {
            return TtsDispatch.RejectedEmptyText("文本片段为空或全空白，无可朗读内容")
        }
        if (rate < RATE_MIN || rate > RATE_MAX) {
            return TtsDispatch.RejectedRateOutOfRange(
                rate,
                "语速倍率 $rate 越界（允许 $RATE_MIN..$RATE_MAX）",
            )
        }
        val index = queue.size
        queue.add(segment)
        lastRate = rate
        sink?.invoke(TtsProgress(segment.seq, 0, SpeechState.QUEUED))
        return TtsDispatch.Accepted(index)
    }

    override fun pause(): TtsControlResult {
        if (currentSeq < 0 && queue.isEmpty()) return TtsControlResult.Idle
        sink?.invoke(TtsProgress(activeSeq(), currentOffset, SpeechState.PAUSED))
        return TtsControlResult.Paused
    }

    override fun resume(): TtsControlResult {
        if (currentSeq < 0 && queue.isEmpty()) return TtsControlResult.Idle
        sink?.invoke(TtsProgress(activeSeq(), currentOffset, SpeechState.SPEAKING))
        return TtsControlResult.Resumed
    }

    override fun setProgressSink(sink: (TtsProgress) -> Unit) {
        this.sink = sink
    }

    /** 测试缝：取队首进入朗读，产出 SPEAKING 回执；队列空返回 `null`。 */
    fun advance(): TtsProgress? {
        if (queue.isEmpty()) return null
        currentSeq = queue.removeAt(0).seq
        currentOffset = 0
        val progress = TtsProgress(currentSeq, currentOffset, SpeechState.SPEAKING)
        sink?.invoke(progress)
        return progress
    }

    /** 测试缝：当前片段读完，产出 DONE 回执；无当前片段返回 `null`。 */
    fun markDone(): TtsProgress? {
        if (currentSeq < 0) return null
        val progress = TtsProgress(currentSeq, currentOffset, SpeechState.DONE)
        sink?.invoke(progress)
        currentSeq = -1
        return progress
    }

    /** 测试缝：当前片段以指定失败分类收口；无当前片段返回 `null`。 */
    fun failCurrent(failure: TtsFailure): TtsProgress? {
        if (currentSeq < 0) return null
        val progress = TtsProgress(currentSeq, currentOffset, SpeechState.FAILED, failure)
        sink?.invoke(progress)
        currentSeq = -1
        return progress
    }

    private fun activeSeq(): Int =
        if (currentSeq >= 0) currentSeq else queue.firstOrNull()?.seq ?: -1

    public companion object {
        /** 语速倍率下限兜底：规格未给区间，按朗读通行下限 0.5 倍收口。 */
        const val RATE_MIN: Double = 0.5

        /** 语速倍率上限兜底：按通行上限 2.0 倍收口，防倍率失真咬字。 */
        const val RATE_MAX: Double = 2.0
    }
}

// ── 三、音频焦点端口 ──

/**
 * 音频焦点端口（副作用端口，实现可换）。
 *
 * 谁消费：`core/audio/SfxPriorityPolicy.kt`（裁决打断 / 占用后申请焦点；被抢占
 * 时按 [FocusStrategy.PAUSE] 暂停或 [FocusStrategy.DUCK] 降音量）；长音朗读
 * （`core/voice/SpeechChunkPlanner.kt` 派生的播放）：被来电 / 通知抢占让出，归还
 * 后续读。
 *
 * 边界：不裁决谁优先（归音效优先级内核）；只表达申请 / 让出 / 抢占降级 / 持有者
 * 查询；抢占事件以 [FocusEvent] 纯数据回执。
 */
interface AudioFocusPort {

    /**
     * 申请焦点；重复申请同一持有者落 [FocusResult.AlreadyHeld]；空标识落
     * [FocusResult.Rejected]。已有他人持有时，先按对方降级策略发抢占事件，再转交。
     */
    fun request(holder: String, strategy: FocusStrategy): FocusResult

    /** 让出焦点；从未持有就让出落 [FocusResult.Rejected]，不抛异常。 */
    fun release(holder: String): FocusResult

    /** 查询当前焦点持有者；无人持有返回 `null`。 */
    fun currentHolder(): String?

    /** 挂接焦点事件回执槽；抢占 / 归还 / 让出以 [FocusEvent] 纯数据回调。 */
    fun setFocusSink(sink: (FocusEvent) -> Unit)
}

/** 被抢占时的降级策略位：暂停续读，或降音量继续。 */
enum class FocusStrategy {
    /** 暂停：被抢占方停下，归还后从断点恢复。 */
    PAUSE,
    /** 降音量：被抢占方压低音量继续，不中断播放。 */
    DUCK,
}

/** 焦点申请 / 让出结果封闭分型。 */
sealed interface FocusResult {

    /** 申请成功，焦点归 [holder]。 */
    data class Granted(val holder: String) : FocusResult

    /** 申请或让出被拒收：[reason] 为可读原因（空标识 / 未持有）。 */
    data class Rejected(val holder: String, val reason: String) : FocusResult

    /** 重复申请：焦点本就由同一持有者持有，不重复抢占自己。 */
    data object AlreadyHeld : FocusResult

    /** 让出成功：焦点已交还，待归还方按事件回执恢复。 */
    data class Released(val holder: String) : FocusResult
}

/** 焦点事件回执纯数据：被抢占 / 归还 / 让出；不夹带平台焦点句柄。 */
sealed interface FocusEvent {

    /** [holder] 被新申请者抢占；降级策略按其登记的 [strategy] 执行。 */
    data class Preempted(val holder: String, val strategy: FocusStrategy) : FocusEvent

    /** 此前被抢占的 [holder] 重新拿回焦点，可从断点续播。 */
    data class Regained(val holder: String) : FocusEvent

    /** [holder] 主动让出焦点。 */
    data class Released(val holder: String) : FocusEvent
}

/** 一条焦点调用记录；测试用它核对调用顺序，生产实现可不留痕。 */
data class FocusCall(val action: String, val holder: String)

/**
 * 录音式假实现：记录每次申请 / 让出的调用序，按栈式抢占模拟焦点转移，事件同步
 * 投递到已挂接的槽；不落平台音频通道，测试结束随实例回收。
 */
class RecordingAudioFocus : AudioFocusPort {

    private var current: String? = null
    private var currentStrategy: FocusStrategy = FocusStrategy.PAUSE
    private val waiting: MutableList<String> = mutableListOf()
    private val log: MutableList<FocusCall> = mutableListOf()
    private var sink: ((FocusEvent) -> Unit)? = null

    /** 调用序快照：按发生先后排列，只读副本。 */
    val calls: List<FocusCall> get() = synchronized(log) { log.toList() }

    override fun request(holder: String, strategy: FocusStrategy): FocusResult {
        log += FocusCall("request", holder)
        if (holder.isEmpty()) {
            return FocusResult.Rejected(holder, "持有者标识为空，整次申请拒绝")
        }
        if (current == holder) return FocusResult.AlreadyHeld

        val occupant = current
        if (occupant != null) {
            waiting.add(occupant)
            sink?.invoke(FocusEvent.Preempted(occupant, currentStrategy))
        }
        current = holder
        currentStrategy = strategy
        return FocusResult.Granted(holder)
    }

    override fun release(holder: String): FocusResult {
        log += FocusCall("release", holder)
        if (current != holder) {
            return FocusResult.Rejected(holder, "当前未由该持有者持有，让出无效")
        }
        sink?.invoke(FocusEvent.Released(holder))
        current = null
        val next = waiting.removeFirstOrNull()
        if (next != null) {
            current = next
            sink?.invoke(FocusEvent.Regained(next))
        }
        return FocusResult.Released(holder)
    }

    override fun currentHolder(): String? = current

    override fun setFocusSink(sink: (FocusEvent) -> Unit) {
        this.sink = sink
    }
}
