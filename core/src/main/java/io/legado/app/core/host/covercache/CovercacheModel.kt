package io.legado.app.core.host.covercache

/**
 * 封面缓存键与容量模型（纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 事件与状态枚举，不引用其他 host 包）。
 *
 * 解决什么：按书 id 与封面尺寸生成跨会话稳定的缓存键，键由规范串 FNV-1a 散列折叠为
 * 十六进制指纹；条目超容量时按命中少优先、再按最近使用早逐出，并给出被淘汰的键。
 *
 * 口径（对齐派单判据）：
 * - 规范串 = 书 id + 宽 + 高，同书同尺寸恒出同键，不同尺寸必出不同键（判据①）；
 * - 键指纹为 32 位 FNV-1a 散列的十六进制，不含随机源（判据②）；
 * - 超容量逐出一条最不活跃条目，被淘汰键记入快照 evictedKeys（判据③）；
 * - 同书同尺寸重复写入覆盖尺寸标签，不新增条目（判据④）；
 * - 书 id 为空或宽高非正判 Failed；容量低于下限钳位并记 invalid（判据⑤）；
 * - 四态收口：Ready / Degraded（出现过非法容量）/ Empty（空缓存）/ Failed（判据⑥）。
 */

/**
 * 缓存键请求：书 id 与封面尺寸均为整数口径；稳定键由 [stableKey] 派生。
 */
data class CoverKey(
    val bookId: String,
    val width: Int,
    val height: Int,
) {

    /** 规范串：参与散列的唯一输入，分隔符固定，避免相邻字符粘连出歧义。 */
    fun canonical(): String = "$bookId|${width}x${height}"

    /** 稳定缓存键：`cv-<八位十六进制指纹>-<宽>x<高>`，纯确定性、无随机源。 */
    fun stableKey(): String {
        val hash = CovercacheHasher.fnv1a32(canonical())
        return "cv-" + CovercacheHasher.hex32(hash) + "-${width}x${height}"
    }
}

/**
 * 缓存条目（不可变）。
 *
 * @property key 稳定缓存键；同键重复 [CovercacheEvent.Put] 覆盖尺寸标签，不新增条目。
 * @property bookId 所属书 id。
 * @property hits 累计命中次数；逐出时命中少者优先。
 * @property lastUsedMs 最近使用毫秒值（由事件入参携带，Host 不取系统时钟）。
 */
data class CacheEntry(
    val key: String,
    val bookId: String,
    val width: Int,
    val height: Int,
    val hits: Int,
    val lastUsedMs: Long,
)

/**
 * 缓存快照（不可变，外部只读）。
 *
 * @property entries 当前条目列表；恒满足 size ≤ capacity。
 * @property capacity 当前容量下限 4；SetCapacity 小于 4 回落 4。
 * @property evictedKeys 本轮会话被淘汰键的累计记录，供台账核对。
 */
data class CacheState(
    val entries: List<CacheEntry>,
    val capacity: Int,
    val evictedKeys: List<String>,
) {
    companion object {
        /** 空快照：零条目、默认容量、无淘汰记录。 */
        fun empty(capacity: Int): CacheState = CacheState(emptyList(), capacity, emptyList())
    }
}

/** 事件封闭集合：壳层发动作，迁移规则收口在 [CovercacheHost]。 */
sealed interface CovercacheEvent {

    /** 写入一条封面缓存；同键覆盖，超容量逐出最不活跃条目。 */
    data class Put(val bookId: String, val width: Int, val height: Int, val nowMs: Long) :
        CovercacheEvent

    /** 按稳定键查询；命中则 hits+1、刷新 lastUsedMs，未命中返回 null。 */
    data class Get(val key: String, val nowMs: Long) : CovercacheEvent

    /** 手动逐出一条最不活跃条目；空缓存计 rejected。 */
    data class Evict(val nowMs: Long) : CovercacheEvent

    /** 调整容量；小于下限钳位到下限并计 invalid；缩容后条目回落至新容量以内。 */
    data class SetCapacity(val n: Int) : CovercacheEvent

    /** 复位到空缓存（累计统计不清零）。 */
    data object Reset : CovercacheEvent
}

/** 本包内收口标记：最近一条事件的处置结果。 */
enum class CovercacheMark {
    PLAIN,
    HIT,
    MISS,
    EVICTED,
    OVERWRITE,
    INVALID,
    REJECTED,
}

/**
 * 宿主显式状态。
 *
 * - [Ready] 常规；
 * - [Degraded] 有非法容量入参；
 * - [Empty] 空缓存；
 * - [Failed] 书 id 或尺寸非法。
 */
enum class CovercacheStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/**
 * 纯整数散列器：FNV-1a 32 位与十六进制折叠，不依赖 java.util 格式化与随机源。
 */
object CovercacheHasher {

    private const val FNV_BASIS: Int = -2128831035
    private const val FNV_PRIME: Int = 16777619
    private val HEX = "0123456789abcdef"

    /** FNV-1a 32 位散列：逐字符异或再乘质数，Int 溢出按补码回绕。 */
    fun fnv1a32(input: String): Int {
        var h = FNV_BASIS
        for (c in input) {
            h = h xor c.code
            h *= FNV_PRIME
        }
        return h
    }

    /** 把 32 位整数折成定长八位十六进制串，负数按无符号位移展开。 */
    fun hex32(value: Int): String {
        var x = value
        val out = StringBuilder(8)
        repeat(8) {
            out.append(HEX[(x ushr 28) and 15])
            x = x shl 4
        }
        return out.toString()
    }
}
