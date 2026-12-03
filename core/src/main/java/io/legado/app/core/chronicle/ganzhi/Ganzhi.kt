package io.legado.app.core.chronicle.ganzhi

/**
 * 十天干：序位 0..9 固定；[label] 为天干字，序位是配甲子与年差取模的唯一来源，禁另立副本。
 */
enum class Stem(val label: Char) {
    JIA('甲'), YI('乙'), BING('丙'), DING('丁'), WU('戊'),
    JI('己'), GENG('庚'), XIN('辛'), REN('壬'), GUI('癸');

    companion object {
        /** 序位 → 天干；越界返 null，不就近折位。 */
        fun of(index: Int): Stem? = entries.getOrNull(index)

        /** 天干字 → 天干；字不在表内返 null。 */
        fun byLabel(ch: Char): Stem? = entries.firstOrNull { it.label == ch }
    }
}

/**
 * 十二地支：序位 0..11 固定；[label] 为地支字，序位与天干同位循环配成六十甲子。
 */
enum class Branch(val label: Char) {
    ZI('子'), CHOU('丑'), YIN('寅'), MAO('卯'), CHEN('辰'), SI('巳'),
    WU('午'), WEI('未'), SHEN('申'), YOU('酉'), XU('戌'), HAI('亥');

    companion object {
        /** 序位 → 地支；越界返 null，不就近折位。 */
        fun of(index: Int): Branch? = entries.getOrNull(index)

        /** 地支字 → 地支；字不在表内返 null。 */
        fun byLabel(ch: Char): Branch? = entries.firstOrNull { it.label == ch }
    }
}

/**
 * 一个合法干支（六十甲子之一）。
 *
 * 非法配法（奇偶不配，如「甲丑」）在六十甲子中不存在，不能构造：只能经 [Companion.of] /
 * [Companion.indexOf] 或解析件产出。[index] 为 0..59 的甲子序位，合法构造必然非空。
 */
class Ganzhi private constructor(val stem: Stem, val branch: Branch) {

    /** 甲子序位 0..59；构造合法故非空。 */
    val index: Int = indexOf(stem, branch)!!

    /** 干支两字串（如「甲子」）。 */
    val label: String get() = stem.label.toString() + branch.label

    /** 下一轮甲子；序位 59 循环回 0。 */
    fun next(): Ganzhi = of((index + 1) % CYCLE)!!

    /** 上一轮甲子；序位 0 循环回 59。 */
    fun prev(): Ganzhi = of((index + CYCLE - 1) % CYCLE)!!

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is Ganzhi) return false
        return stem == other.stem && branch == other.branch
    }

    override fun hashCode(): Int = 31 * stem.ordinal + branch.ordinal

    override fun toString(): String = label

    companion object {
        /** 六十甲子周期；纪年、纪月、纪日均以此数循环。 */
        const val CYCLE: Int = 60

        /** 六十甲子全表，序位 0..59 与年差取模一一对应，构建后只读。 */
        val cycle: List<Ganzhi> = (0 until CYCLE).map { of(it)!! }

        /** 干支配法 → 干支；奇偶不配返 null（不构造非法干支）。 */
        fun pair(stem: Stem, branch: Branch): Ganzhi? = indexOf(stem, branch)?.let { of(it) }

        /** 序位 → 干支；序位越界（非 0..59）返 null。 */
        fun of(index: Int): Ganzhi? {
            if (index !in 0 until CYCLE) return null
            val stem = Stem.of(index % Stem.entries.size)!!
            val branch = Branch.of(index % Branch.entries.size)!!
            return Ganzhi(stem, branch)
        }

        /**
         * 天干 + 地支 → 甲子序位；奇偶不配（六十甲子无此配法）返 null。
         * 判据：序位 i 同时满足 i mod 10 = 天干序、i mod 12 = 地支序；存在即合法。
         */
        fun indexOf(stem: Stem, branch: Branch): Int? {
            val s = stem.ordinal
            val b = branch.ordinal
            return (0 until CYCLE).firstOrNull { it % Stem.entries.size == s && it % Branch.entries.size == b }
        }
    }
}
