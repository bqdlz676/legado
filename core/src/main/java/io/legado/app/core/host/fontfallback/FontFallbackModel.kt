package io.legado.app.core.host.fontfallback

import kotlin.math.max

/**
 * 字体缺字回退状态机模型（包 C）。
 *
 * 解决什么：正文遇到主字体画不出的码位时，按主字体 → 回退字体链逐级下探，返回第一个
 * 覆盖该码位的字体；全链都不覆盖时显式判为 tofu（缺字方框）。本件只做纯数据裁决，
 * 不加载真实字体文件、不读网络与时钟，区间覆盖表以码位 [IntRange] 表达。
 *
 * 口径（对齐派单判据）：
 * - 主字体不覆盖则依次试 fallbacks，返回第一个覆盖者（判据①）；
 * - 全链不覆盖返回 tofu=true、family=null，计 miss（判据②）；
 * - 链上限 [CHAIN_CAP]（主字体 + 回退共 4 条），超限截断计 clamped（判据③）；
 * - 回退里出现主字体或已出现过的家族判为循环引用，去重后计 cycle（判据④）；
 * - 相邻 / 重叠区间合并，区间表恒为升序，contains 二分查找（判据⑤）；
 * - 宿主四态：Ready / Degraded（有截断或环）/ Empty（未注册）/ Failed（判据⑥）。
 */

/**
 * 一条字体回退链。
 *
 * @property primary 主字体家族名。
 * @property fallbacks 按优先级排列的回退家族名；注册时已去环、截断。
 */
data class FontChain(
    val primary: String,
    val fallbacks: List<String>,
)

/**
 * 码位覆盖表：一组升序、已合并的闭区间。
 *
 * @property ranges 升序区间列表，相邻 / 重叠项在注册时已合并。
 */
data class Coverage(
    val ranges: List<IntRange>,
) {

    /** 二分查找：codePoint 落在任一区间内即覆盖。 */
    fun contains(codePoint: Int): Boolean {
        var lo = 0
        var hi = ranges.size - 1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val range = ranges[mid]
            when {
                codePoint < range.first -> hi = mid - 1
                codePoint > range.last -> lo = mid + 1
                else -> return true
            }
        }
        return false
    }

    companion object {
        /** 合并原始区间：按左端点排序，重叠或相邻（后一段首 == 前一段尾 + 1）并成一段。 */
        fun merge(raw: List<IntRange>): Coverage {
            if (raw.isEmpty()) {
                return Coverage(emptyList())
            }
            val sorted = raw.sortedBy { it.first }
            val out = mutableListOf<IntRange>()
            var current = sorted[0]
            for (range in sorted.drop(1)) {
                if (range.first <= current.last + 1) {
                    current = IntRange(current.first, max(current.last, range.last))
                } else {
                    out.add(current)
                    current = range
                }
            }
            out.add(current)
            return Coverage(out)
        }
    }
}

/**
 * 字体库快照（不可变，外部只读）。
 *
 * @property chains 家族名 -> 回退链。
 * @property coverage 家族名 -> 覆盖表。
 */
data class ResolveState(
    val chains: Map<String, FontChain>,
    val coverage: Map<String, Coverage>,
) {

    companion object {
        /** 空快照：未注册任何家族。 */
        val Empty: ResolveState = ResolveState(emptyMap(), emptyMap())
    }
}

/** 字体裁决事件封闭集合：迁移规则收口在 [FontFallbackHost]。 */
sealed interface FontEvent {

    /** 注册一条回退链及其覆盖表。 */
    data class Register(val chain: FontChain, val coverage: Coverage) : FontEvent

    /** 按家族名起始链，裁决某码位落在哪个字体。 */
    data class Resolve(val family: String, val codePoint: Int) : FontEvent

    /** 注销一个家族及其覆盖表。 */
    data class Unregister(val family: String) : FontEvent

    /** 清空整个字体库。 */
    data object Reset : FontEvent
}

/** 单次裁决回执：命中字体；未命中时 family=null、tofu=true。 */
data class ResolveResult(
    val family: String?,
    val tofu: Boolean,
)

/**
 * 宿主显式状态。
 * [Ready] 常规；[Degraded] 注册过程发生过截断或循环引用；[Empty] 未注册；[Failed] 输入非法。
 */
enum class FontStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/** 最近一次事件的处置标记，供观测打点与单测断言。 */
enum class FontMark {
    PLAIN,
    MISS,
    CLAMPED,
    CYCLE,
    REJECTED,
    INVALID,
}

/** 链上限：主字体 + 回退共 4 条，回退最多 3 条。 */
const val CHAIN_CAP: Int = 4
