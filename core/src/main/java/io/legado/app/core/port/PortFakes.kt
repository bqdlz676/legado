package io.legado.app.core.port

import java.util.Collections

/**
 * 端口假实现集（测试替身，非生产件）。
 *
 * 为什么单独立一件：既有 [FakeRandomPort] / [FakeKeyValueStorePort] / [FakeFilePort] 是
 * 通用内存桩，只能做最朴素的往返；内核件在装配夹具时还需要「预置脚本序列 + 事后取证留痕」
 * 两类能力——固定时间线、固定随机序列、第 N 次写入失败、路径越界裁决、读失败注入。本文件
 * 四件假实现各自只实现对应既有端口接口，不改接口签名；生产装配仍由接线层提供平台实现。
 *
 * 双向口径：每件都既可以向内喂固定脚本（预置），又可以向外回读调用记录与结果分型（取证）；
 * 边界一律走 sealed 结果或明确降级语义，不抛异常、不静默重复末值、不留空白态。
 */

// ===================== ClockPort · 脚本时钟 =====================

/**
 * 脚本时钟：按预置时刻序列逐个回读，指针可前移 / 回拨（回拨用于时间倒流用例），回读次数
 * 与历史序列全程留痕。
 *
 * 为什么指针而不是固定值：超时判定、周累计、复习调度这类件需要钉住「先读什么时刻、再读
 * 什么时刻」的相对次序；固定值桩表达不了倒流与跳变。脚本耗尽后不静默重复最后一个值，而是
 * 给出 [ClockReadOutcome.Exhausted] 分型，真实时刻哨兵见 [SENTINEL_EXHAUSTED]。
 *
 * 边界：空脚本每次回读都是 Exhausted（size = 0）；指针越界不落盘异常，等下一次回读定型。
 */
class ScriptedClock(script: List<Long>) : ClockPort {

    /** 一次时钟回读的封闭结果：脚本命中 / 脚本耗尽。 */
    sealed interface ClockReadOutcome {
        /** 命中脚本第 [index] 格，回读时刻 [millis]。 */
        data class Served(val index: Int, val millis: Long) : ClockReadOutcome

        /** 指针请求到第 [requestedIndex] 格，但脚本总长只有 [scriptSize]。 */
        data class Exhausted(val requestedIndex: Int, val scriptSize: Int) : ClockReadOutcome
    }

    private val timeline: List<Long> = script.toList()
    private var pointer: Int = 0
    private var _readCount: Int = 0
    private val _history: MutableList<Long> = mutableListOf()

    /** 最近一次回读的封闭结果；构造后首次回读前为 Exhausted 占位。 */
    var lastOutcome: ClockReadOutcome = ClockReadOutcome.Exhausted(-1, timeline.size)
        private set

    override fun nowMillis(): Long {
        _readCount++
        if (pointer in timeline.indices) {
            val value = timeline[pointer]
            lastOutcome = ClockReadOutcome.Served(pointer, value)
            _history.add(value)
            pointer++
            return value
        }
        lastOutcome = ClockReadOutcome.Exhausted(pointer, timeline.size)
        return SENTINEL_EXHAUSTED
    }

    /** 指针前移 [step] 格；[step] 为负即回拨（时间倒流用例把指针指回更早的格）。 */
    fun seek(step: Int) {
        pointer += step
    }

    /** 回读次数（含耗尽那次）；供夹具断言「该件一共读了几次时钟」。 */
    val readCount: Int get() = _readCount

    /** 已成功回读的时刻历史快照，按调用顺序排列。 */
    fun history(): List<Long> = _history.toList()

    /** 指针与计数归零；供用例之间隔离状态。 */
    fun reset() {
        pointer = 0
        _readCount = 0
        _history.clear()
        lastOutcome = ClockReadOutcome.Exhausted(-1, timeline.size)
    }

    companion object {
        /** 脚本耗尽时回读的哨兵；判读必须看 [lastOutcome]，不许拿哨兵当真实时刻。 */
        const val SENTINEL_EXHAUSTED: Long = Long.MIN_VALUE
    }
}

// ===================== RandomPort · 脚本随机 =====================

/** 一次随机调用的取证记录：方法名、入参（bound / size，nextLong 记 0）、产出值。 */
data class RandomCall(val method: String, val argument: Int, val produced: Long)

/**
 * 脚本随机：先按预置 Long 序列逐个产出；序列耗尽后回落固定种子的确定性 LCG，同种子在任何
 * JVM 上序列一致，断言可逐位钉死。
 *
 * 为什么需要回落：部分用例消费随机次数超过脚本长度（如批量洗牌），直接抛或静默重复首值都
 * 会破坏夹具；回落固定种子既保证可复现，又能在 [lastOutcome] 里区分「脚本值」与「回落值」。
 * 调用全程留痕（[calls] / [callCount]），供事后断言抽签 / 扰动次序。
 */
class ScriptedRandom(
    private val script: List<Long>,
    private val fallbackSeed: Long = FALLBACK_SEED,
) : RandomPort {

    /** 一次随机产出的封闭结果：脚本命中 / 固定种子回落。 */
    sealed interface RandomOutcome {
        /** 取自脚本第 [index] 格，值 [value]。 */
        data class Scripted(val index: Int, val value: Long) : RandomOutcome

        /** 脚本耗尽后由固定种子 LCG 产出；[call] 是总调用序号。 */
        data class Fallback(val value: Long, val call: Int) : RandomOutcome
    }

    private var cursor: Int = 0
    private var fallbackState: Long = fallbackSeed and LCG_MASK
    private var _callCount: Int = 0
    private val _calls: MutableList<RandomCall> = mutableListOf()

    /** 最近一次原始长整型产出的封闭结果。 */
    var lastOutcome: RandomOutcome = RandomOutcome.Fallback(0L, 0)
        private set

    override fun nextInt(bound: Int): Int {
        if (bound <= 0) {
            _calls.add(RandomCall("nextInt", bound, 0L))
            return 0
        }
        val raw = nextLongRaw()
        val value = ((raw and LCG_MASK) % bound.toLong()).toInt()
        _calls.add(RandomCall("nextInt", bound, value.toLong()))
        return value
    }

    override fun nextLong(): Long {
        val raw = nextLongRaw()
        _calls.add(RandomCall("nextLong", 0, raw))
        return raw
    }

    override fun nextBytes(size: Int): ByteArray {
        if (size <= 0) return ByteArray(0)
        val out = ByteArray(size)
        for (i in out.indices) {
            out[i] = nextLongRaw().toByte()
        }
        _calls.add(RandomCall("nextBytes", size, out.size.toLong()))
        return out
    }

    /** 取原始长整型：脚本优先，耗尽回落 LCG；同时推进取证计数与结果分型。 */
    private fun nextLongRaw(): Long {
        _callCount++
        if (cursor in script.indices) {
            val value = script[cursor]
            lastOutcome = RandomOutcome.Scripted(cursor, value)
            cursor++
            return value
        }
        advanceFallback()
        lastOutcome = RandomOutcome.Fallback(fallbackState, _callCount)
        return fallbackState
    }

    /** 推进一格回落 LCG（Numerical Recipes 常数，只要求确定性，不要求密码学强度）。 */
    private fun advanceFallback() {
        fallbackState = (fallbackState * LCG_MULT + LCG_ADD) and LCG_MASK
    }

    /** 总原始产出次数（nextInt / nextLong / nextBytes 逐字节各计一格）。 */
    val callCount: Int get() = _callCount

    /** 全部调用的取证快照，按调用顺序排列。 */
    fun calls(): List<RandomCall> = _calls.toList()

    companion object {
        /** 回落种子兜底取值：规格未指定随机种子，取固定常数保证跨 JVM 可复现。 */
        const val FALLBACK_SEED: Long = 42L
        private const val LCG_MASK: Long = 9223372036854775807L
        private const val LCG_MULT: Long = 6364136223846793005L
        private const val LCG_ADD: Long = 1442695040888963407L
    }
}

// ===================== KeyValueStorePort · 内存键值 =====================

/** 键值写入 / 删除的操作类型。 */
enum class StoreOp { PUT, REMOVE }

/** 一条写入留痕记录：序号、操作、键、旧值、新值、是否成功落地。 */
data class WriteRecord(
    val ordinal: Int,
    val op: StoreOp,
    val key: String,
    val oldValue: String?,
    val newValue: String?,
    val succeeded: Boolean,
)

/**
 * 内存键值桩：线程安全哈希表 + 写入顺序留痕 + 可注入第 N 次写入失败。
 *
 * 为什么留痕：缓存淘汰、偏好回写这类件需要断言「先写了哪个键、覆盖前旧值是什么」；只给
 * 最终表快照复原不出次序。失败注入用于测「写一半落盘失败」的回滚路径：失败当次不改表，旧值
 * 原样保留，结果经 [lastResult] 分型回读。
 *
 * 接口面只有全量 [keys]；按前缀列举是本桩专属取证面 [keysWithPrefix]，不回写接口。
 */
class InMemoryKeyValueStore : KeyValueStorePort {

    /** 一次写入尝试的封闭结果。 */
    sealed interface WriteResult {
        /** 写入落地；[ordinal] 是写入序号（1 起，仅计 PUT）。 */
        data class Ok(val key: String, val value: String, val ordinal: Int) : WriteResult

        /** 空串键被契约忽略，未入表。 */
        data class RejectedBlankKey(val attempted: String) : WriteResult

        /** 第 [ordinal] 次写入按注入策略失败；[rolledBack] 表示旧值是否仍在表内。 */
        data class FailedAt(
            val ordinal: Int,
            val key: String,
            val reason: String,
            val rolledBack: Boolean,
        ) : WriteResult
    }

    private val table: MutableMap<String, String> =
        Collections.synchronizedMap(LinkedHashMap())
    private val trail: MutableList<WriteRecord> = mutableListOf()
    private var writeOrdinal: Int = 0
    private var failOnOrdinal: Int? = null

    /** 最近一次写入尝试的封闭结果；构造后首次写入前为占位。 */
    var lastResult: WriteResult = WriteResult.RejectedBlankKey("")
        private set

    override fun getString(key: String): String? = table[key]

    override fun putString(key: String, value: String) {
        if (key.isEmpty()) {
            lastResult = WriteResult.RejectedBlankKey(key)
            return
        }
        synchronized(this) {
            writeOrdinal++
            val ordinal = writeOrdinal
            val oldValue = table[key]
            if (failOnOrdinal == ordinal) {
                trail.add(WriteRecord(ordinal, StoreOp.PUT, key, oldValue, value, succeeded = false))
                lastResult = WriteResult.FailedAt(
                    ordinal = ordinal,
                    key = key,
                    reason = "注入的第 $ordinal 次写入失败",
                    rolledBack = oldValue != null,
                )
                return
            }
            table[key] = value
            trail.add(WriteRecord(ordinal, StoreOp.PUT, key, oldValue, value, succeeded = true))
            lastResult = WriteResult.Ok(key, value, ordinal)
        }
    }

    override fun remove(key: String) {
        synchronized(this) {
            val oldValue = table.remove(key)
            writeOrdinal++
            trail.add(
                WriteRecord(writeOrdinal, StoreOp.REMOVE, key, oldValue, null, succeeded = oldValue != null),
            )
        }
    }

    override fun keys(): Set<String> = synchronized(table) { table.keys.toSet() }

    /** 按前缀列举当前键；无命中返回空集合（不假造占位键）。 */
    fun keysWithPrefix(prefix: String): Set<String> = synchronized(table) {
        table.keys.filter { it.startsWith(prefix) }.toSet()
    }

    /** 写入顺序留痕快照，按序号排列。 */
    fun trail(): List<WriteRecord> = synchronized(trail) { trail.toList() }

    /**
     * 注入失败：第 [ordinal] 次 PUT（1 起）落地失败并保留旧值；传 `null` 解除注入。
     * 为什么按序号而不是按键：故障注入要能复现「第几次写坏」，按键无法区分重复覆盖。
     */
    fun failWriteAt(ordinal: Int?) {
        failOnOrdinal = ordinal
    }
}

// ===================== FilePort · 内存文件桩 =====================

/**
 * 内存文件桩：只读快照可开关，路径越界一律裁决拒绝，读失败可按路径注入。
 *
 * 为什么路径裁决放在桩里：生产实现挡平台目录句柄，纯 JVM 夹具若不裁决，`../etc` 之类越界
 * 路径会被当成普通相对键混进表里，逃逸用例就测不出来。拒绝 / 注入 / 缺失 / 命中四态经
 * [lastRead] 与 [lastVerdict] 分型回读，不抛异常。
 */
class InMemoryFilePort(
    seed: Map<String, ByteArray> = emptyMap(),
    private val readOnly: Boolean = false,
) : FilePort {

    /** 路径合法性裁决：通过 / 拒绝（带原因）。 */
    sealed interface PathVerdict {
        data class Accepted(val path: String) : PathVerdict
        data class Rejected(val path: String, val reason: String) : PathVerdict
    }

    /** 一次读操作的封闭结果：命中 / 缺失 / 注入失败 / 路径拒绝。 */
    sealed interface ReadOutcome {
        data class Ok(val path: String, val bytes: Int) : ReadOutcome
        data class Missing(val path: String) : ReadOutcome
        data class InjectedFailure(val path: String, val reason: String) : ReadOutcome
        data class RejectedPath(val path: String, val reason: String) : ReadOutcome
    }

    private val table: MutableMap<String, ByteArray> =
        Collections.synchronizedMap(LinkedHashMap())
    private val readFailures: MutableSet<String> = mutableSetOf()

    /** 最近一次路径裁决。 */
    var lastVerdict: PathVerdict = PathVerdict.Accepted("")
        private set

    /** 最近一次读结果。 */
    var lastRead: ReadOutcome = ReadOutcome.Missing("")
        private set

    init {
        seed.forEach { (path, bytes) -> table[path] = bytes.copyOf() }
    }

    override fun exists(path: String): Boolean {
        val verdict = validate(path)
        lastVerdict = verdict
        return verdict is PathVerdict.Accepted && table.containsKey(path)
    }

    override fun readBytes(path: String): ByteArray? {
        val verdict = validate(path)
        lastVerdict = verdict
        if (verdict !is PathVerdict.Accepted) {
            lastRead = ReadOutcome.RejectedPath(path, (verdict as? PathVerdict.Rejected)?.reason ?: "路径被拒绝")
            return null
        }
        synchronized(readFailures) {
            if (path in readFailures) {
                lastRead = ReadOutcome.InjectedFailure(path, "注入的读失败")
                return null
            }
        }
        val bytes = table[path]
        return if (bytes == null) {
            lastRead = ReadOutcome.Missing(path)
            null
        } else {
            lastRead = ReadOutcome.Ok(path, bytes.size)
            bytes.copyOf()
        }
    }

    override fun writeBytes(path: String, bytes: ByteArray): Boolean {
        val verdict = validate(path)
        lastVerdict = verdict
        if (verdict !is PathVerdict.Accepted) return false
        if (readOnly) return false
        synchronized(table) { table[path] = bytes.copyOf() }
        return true
    }

    override fun readText(path: String): String? =
        readBytes(path)?.let { String(it, Charsets.UTF_8) }

    override fun writeText(path: String, text: String): Boolean =
        writeBytes(path, text.toByteArray(Charsets.UTF_8))

    override fun delete(path: String): Boolean {
        val verdict = validate(path)
        lastVerdict = verdict
        if (verdict !is PathVerdict.Accepted || readOnly) return false
        return table.remove(path) != null
    }

    /** 把 [path] 列入注入读失败名单；该路径之后每次读取都回 [ReadOutcome.InjectedFailure]。 */
    fun failReadOn(path: String) {
        synchronized(readFailures) { readFailures.add(path) }
    }

    /** 当前内存表快照：路径到字节副本；供用例断言落盘结果。 */
    fun snapshot(): Map<String, ByteArray> = synchronized(table) {
        table.mapValues { it.value.copyOf() }
    }

    /** 路径合法性裁决：空路径、绝对路径、`..` 逃逸段、超长路径分别给拒绝原因。 */
    private fun validate(path: String): PathVerdict {
        if (path.isEmpty()) return PathVerdict.Rejected(path, "空路径")
        if (path.length > MAX_PATH_LENGTH) {
            return PathVerdict.Rejected(path, "路径超长：超过 $MAX_PATH_LENGTH 字符")
        }
        if (path.startsWith("/")) return PathVerdict.Rejected(path, "绝对路径拒绝：$path")
        val segments = path.split("/")
        if (segments.any { it == ".." }) return PathVerdict.Rejected(path, "含 .. 路径逃逸段")
        return PathVerdict.Accepted(path)
    }

    companion object {
        /** 路径长度上限兜底：规格未给定，取常见相对路径预算 256 字符；超长按拒绝处理。 */
        const val MAX_PATH_LENGTH: Int = 256
    }
}
