package io.legado.app.core.chronicle

import kotlin.math.abs
import kotlin.math.log2
import kotlin.math.pow

/**
 * 国学层十二律吕 · 三分损益生律与五音对应内核（纯 JVM 纯函数；不联网、不读时钟、
 * 不读文件、不引平台包、不生成音频、不写波形文件、不碰播放调度）。
 *
 * ## 职责边界（与既有内核的分工）
 *
 * - 对节气 / 月令层：彼件裁决节气位次、物候与月令文案；本层只回答「十二律名与序位、
 *   三分损益生律序列、各律相对黄钟的频率比与音分、五音配属、六律六吕阴阳」，
 *   不做日期定位、不产出展示句。
 * - 对朗读 / 音效域：律高一期不发声（切片-27 冲突 19：音效槽位未落地，契约面只预留
 *   名称键）；本层只出名称枚举、分数与音分数值，不接播放器、不造音频资产。
 * - 干支 / 农历 / 节气交节时刻归既有 chronicle 件；本层不复算历法，五音五行方位为内置
 *   常量表（通行体系，仓内无《管子》原文，比数标「三分损益通行比，文献待补」，不挂假出处）。
 *
 * ## 口径与边界
 *
 * 生律按「先损后益、隔八相生」的传统次序：黄钟起，三分损一（下生）与三分益一（上生）
 * 交替，上行纯五度链展开十二律；各律频率比归一八度折算到 [1, 2) 区间，音分以黄钟为 0。
 * 本件数值是三分损益（五度相生）律，**不是**十二平均律；两者偏差在条目中逐项给出，
 * 最大偏差出自仲吕（五度圈不闭合，「仲吕极不生」）。
 *
 * 非法入参（序号越界、律名空串 / 未登记、基准频率为 0 / 负 / 非数 / 无穷、生律步越界）
 * 一律落 sealed 结论并带回理由；禁 `null` 兜底、禁就近猜测、禁静默择一、禁抛运行时异常。
 * 基准频率缺省时按黄钟 = 1 的相对口径兜底，并在结论注记中标明「绝对 Hz 未标定」。
 */
interface LuliTemperamentContract {

    /** 生律法口径：现行仅三分损益；十二平均律只作偏差对照，不用于生成律表，禁冒充。 */
    enum class Method(val label: String) {
        /** 三分损益法：先损后益、隔八相生，上下生交替。 */
        SANFEN_SUNYI("三分损益"),
    }

    /** 五音：宫 / 商 / 角 / 徵 / 羽；附五行与方位通行配属（《管子·地员》《礼记·月令》体系）。 */
    enum class Tone(
        val label: String,
        val element: String,
        val direction: String,
    ) {
        /** 宫：土，位中。 */
        GONG("宫", "土", "中"),

        /** 商：金，位西。 */
        SHANG("商", "金", "西"),

        /** 角：木，位东。 */
        JUE("角", "木", "东"),

        /** 徵：火，位南。 */
        ZHI("徵", "火", "南"),

        /** 羽：水，位北。 */
        YU("羽", "水", "北"),
    }

    /** 阴阳归属：六律为阳、六吕为阴；律序偶数位属阳，奇数位属阴。 */
    enum class Polarity(val label: String) {
        /** 六律（阳）：黄钟、太簇、姑洗、蕤宾、夷则、无射。 */
        YANG_LV("六律·阳"),

        /** 六吕（阴）：大吕、夹钟、仲吕、林钟、南吕、应钟。 */
        YIN_LV("六吕·阴"),
    }

    /** 生律方式：黄钟为基准；其余各律交替下生（损一）、上生（益一）。 */
    enum class Generation(val label: String) {
        /** 黄钟：起律基准，不施损益。 */
        BASE("黄钟基准"),

        /** 三分损一 · 下生：弦长损去三分之一，频率上纯五度。 */
        DOWN_SUN("三分损一·下生"),

        /** 三分益一 · 上生：弦长益出三分之一，频率上纯四度（五度链归八同构）。 */
        UP_YI("三分益一·上生"),
    }

    /**
     * 一律条目（不可变）：律序位、律名、阴阳、五音、归一八度比、分数口径、音分与生律顺位。
     *
     * @param index 律序位 0..11，黄钟 0、应钟 11，同八度自低而高。
     * @param name 律名（黄钟 / 大吕 / 太簇 / 夹钟 / 姑洗 / 仲吕 / 蕤宾 / 林钟 / 夷则 / 南吕 / 无射 / 应钟）。
     * @param polarity 六律阳 / 六吕阴。
     * @param tone 五音正声配属；备律不硬配，留空由调用方按体系解读。
     * @param ratio 归一八度相对黄钟频率比（双精度，取值 [1, 2)）。
     * @param fraction 分数口径（归一八度，分子 / 分母），便于回源核对。
     * @param numerator 归一八度分数分子。
     * @param denominator 归一八度分数分母。
     * @param cents 相对黄钟音分（双精度，取值 [0, 1200)）。
     * @param generationRank 生律顺位 0..11：黄钟 0，隔八相生依次展开。
     * @param generation 该律所由的生律方式（黄钟为 [Generation.BASE]）。
     * @param avgDeviationCents 与十二平均律同位半音的偏差音分（三分损益减平均律）。
     */
    data class LuliEntry(
        val index: Int,
        val name: String,
        val polarity: Polarity,
        val tone: Tone?,
        val ratio: Double,
        val fraction: String,
        val numerator: Long,
        val denominator: Long,
        val cents: Double,
        val generationRank: Int,
        val generation: Generation,
        val avgDeviationCents: Double,
    )

    /**
     * 求解结论密封态：解得一律 / 全表 / 环绕一周 / 拒绝，互斥，禁 `null` 兜底。
     * 分支优先级：拒绝先于环绕，环绕先于单条解得；全表仅在基准合法时给出。
     */
    sealed interface LuliOutcome {

        /**
         * 解得一律。
         * @param entry 律条目。
         * @param baseFrequency 实际采用的基准频率（缺省时为 [Contract.DEFAULT_BASE_FREQUENCY]）。
         * @param absoluteFrequency 按基准折算的绝对频率 = 基准 × 归一八度比。
         * @param note 口径注记一句；基准缺省 / 环绕等情形在此留痕，无附加口径为空串。
         */
        data class Resolved(
            val entry: LuliEntry,
            val baseFrequency: Double,
            val absoluteFrequency: Double,
            val note: String,
        ) : LuliOutcome

        /**
         * 解得十二律全表（律序稳定序，自黄钟至应钟）。
         * @param entries 十二条目，顺序固定。
         * @param baseFrequency 实际采用基准频率。
         * @param fallback 基准是否走缺省兜底（true = 黄钟 = 1 相对口径，绝对 Hz 未标定）。
         */
        data class Table(
            val entries: List<LuliEntry>,
            val baseFrequency: Double,
            val fallback: Boolean,
        ) : LuliOutcome

        /**
         * 生律步已绕满十二律一周：三分损益不闭合，第十三律不等于清黄钟，按环内位回指一律。
         * @param wrappedStep 环绕前的原始步号。
         * @param entry 环内回指条目。
         * @param note 不闭合 / 绕行注记一句。
         */
        data class Cycled(
            val wrappedStep: Int,
            val entry: LuliEntry,
            val note: String,
        ) : LuliOutcome

        /** 不可受理：序号越界、律名空或未登记、基准非法、生律步为负等硬伤；[reason] 带回中文理由。 */
        data class Rejected(val reason: String) : LuliOutcome
    }

    /** 判定规则与十二律常量表集中处（纯函数，阈值 / 系数单一来源，供单测逐例核对）。 */
    object Contract {

        /** 十二律总数；律序位闭区间 0..11。 */
        const val COUNT: Int = 12

        /** 缺省基准频率：黄钟 = 1 的相对口径；传统黄钟无固定 Hz，绝对频率须由调用方注入合法基准。 */
        const val DEFAULT_BASE_FREQUENCY: Double = 1.0

        /** 音分换算常量：八度 1200 音分。 */
        private const val CENTS_PER_OCTAVE: Double = 1200.0

        /** 十二律律序固定名（自低而高，黄钟起）；与生律序列不同序，禁混用。 */
        val ORDERED_NAMES: List<String> =
            listOf("黄钟", "大吕", "太簇", "夹钟", "姑洗", "仲吕", "蕤宾", "林钟", "夷则", "南吕", "无射", "应钟")

        /**
         * 十二律常量表（律序 0..11）。
         * 分数为归一八度口径；比数属三分损益通行比，仓内无《管子·地员》原文，文献待补，
         * 不挂假出处。五音配属：宫黄钟、商太簇、角姑洗、徵林钟、羽南吕；余七律为备律。
         */
        private val TABLE: List<LuliEntry> = listOf(
            buildEntry(index = 0, name = "黄钟", polarity = Polarity.YANG_LV, tone = Tone.GONG,
                genRank = 0, generation = Generation.BASE, numerator = 1L, denominator = 1L),
            buildEntry(index = 1, name = "大吕", polarity = Polarity.YIN_LV, tone = null,
                genRank = 7, generation = Generation.DOWN_SUN, numerator = 2187L, denominator = 2048L),
            buildEntry(index = 2, name = "太簇", polarity = Polarity.YANG_LV, tone = Tone.SHANG,
                genRank = 2, generation = Generation.UP_YI, numerator = 9L, denominator = 8L),
            buildEntry(index = 3, name = "夹钟", polarity = Polarity.YIN_LV, tone = null,
                genRank = 9, generation = Generation.DOWN_SUN, numerator = 19683L, denominator = 16384L),
            buildEntry(index = 4, name = "姑洗", polarity = Polarity.YANG_LV, tone = Tone.JUE,
                genRank = 4, generation = Generation.UP_YI, numerator = 81L, denominator = 64L),
            buildEntry(index = 5, name = "仲吕", polarity = Polarity.YIN_LV, tone = null,
                genRank = 11, generation = Generation.DOWN_SUN, numerator = 177147L, denominator = 131072L),
            buildEntry(index = 6, name = "蕤宾", polarity = Polarity.YANG_LV, tone = null,
                genRank = 6, generation = Generation.UP_YI, numerator = 729L, denominator = 512L),
            buildEntry(index = 7, name = "林钟", polarity = Polarity.YIN_LV, tone = Tone.ZHI,
                genRank = 1, generation = Generation.DOWN_SUN, numerator = 3L, denominator = 2L),
            buildEntry(index = 8, name = "夷则", polarity = Polarity.YANG_LV, tone = null,
                genRank = 8, generation = Generation.UP_YI, numerator = 6561L, denominator = 4096L),
            buildEntry(index = 9, name = "南吕", polarity = Polarity.YIN_LV, tone = Tone.YU,
                genRank = 3, generation = Generation.DOWN_SUN, numerator = 27L, denominator = 16L),
            buildEntry(index = 10, name = "无射", polarity = Polarity.YANG_LV, tone = null,
                genRank = 10, generation = Generation.UP_YI, numerator = 59049L, denominator = 32768L),
            buildEntry(index = 11, name = "应钟", polarity = Polarity.YIN_LV, tone = null,
                genRank = 5, generation = Generation.DOWN_SUN, numerator = 243L, denominator = 128L),
        )

        /** 按律序位索引，查表单一来源。 */
        private val INDEX_BY: Map<Int, LuliEntry> = TABLE.associateBy { it.index }

        /** 按律名索引，查表单一来源。 */
        private val NAME_BY: Map<String, LuliEntry> = TABLE.associateBy { it.name }

        /** 按生律顺位索引，隔八相生序列单一来源。 */
        private val GEN_RANK_BY: Map<Int, LuliEntry> = TABLE.associateBy { it.generationRank }

        /**
         * 构造一条律条目并派生比值 / 音分 / 平均律偏差。
         * 〔为什么派生而非写死音分〕比值与分数是常量事实，音分由 `1200·log2(比)` 现算，
         * 避免音分手抄漂移；平均律同位半音比为 `2^(index/12)`，仅作偏差对照，不参与生律。
         */
        private fun buildEntry(
            index: Int,
            name: String,
            polarity: Polarity,
            tone: Tone?,
            genRank: Int,
            generation: Generation,
            numerator: Long,
            denominator: Long,
        ): LuliEntry {
            val ratio = numerator.toDouble() / denominator.toDouble()
            val cents = CENTS_PER_OCTAVE * log2(ratio)
            val avgCents = CENTS_PER_OCTAVE * index / COUNT
            val avgDeviation = cents - avgCents
            return LuliEntry(
                index = index,
                name = name,
                polarity = polarity,
                tone = tone,
                ratio = ratio,
                fraction = "$numerator/$denominator",
                numerator = numerator,
                denominator = denominator,
                cents = cents,
                generationRank = genRank,
                generation = generation,
                avgDeviationCents = avgDeviation,
            )
        }

        /** 基准频率合法性：须为有限正数；0、负值、NaN、无穷一律拒绝。 */
        private fun validBase(baseHz: Double): Boolean =
            !baseHz.isNaN() && !baseHz.isInfinite() && baseHz > 0.0

        /** 基准注记：缺省兜底标明绝对 Hz 未标定；注入合法基准时注记为空。 */
        private fun baseNote(baseHz: Double, fallback: Boolean): String =
            if (fallback) "基准缺省：按黄钟 = 1 相对口径，绝对频率未标定" else ""

        /** 全表条目（律序稳定序）；供表查询与序列派生共用。 */
        fun entries(): List<LuliEntry> = TABLE.toList()

        /**
         * 取十二律全表。基准非法时落 [LuliOutcome.Rejected]，不夹取默认基准。
         * @param baseHz 基准频率；缺省走 [DEFAULT_BASE_FREQUENCY] 相对口径兜底。
         * @param method 生律法口径；现行仅 [Method.SANFEN_SUNYI]。
         */
        fun table(
            baseHz: Double = DEFAULT_BASE_FREQUENCY,
            method: Method = Method.SANFEN_SUNYI,
        ): LuliOutcome {
            if (method != Method.SANFEN_SUNYI) {
                return LuliOutcome.Rejected("生律法未落地：$method，现行仅三分损益")
            }
            if (!validBase(baseHz)) {
                return LuliOutcome.Rejected("基准频率非法：须为有限正数，收到 $baseHz")
            }
            val fallback = baseHz == DEFAULT_BASE_FREQUENCY
            return LuliOutcome.Table(
                entries = TABLE.toList(),
                baseFrequency = baseHz,
                fallback = fallback,
            )
        }

        /**
         * 按律序位取一律。序号须在 0..11；越界（含 -1、12、100）落拒绝，不就近夹取。
         * @param index 律序位 0..11。
         * @param baseHz 基准频率，缺省相对口径兜底。
         */
        fun byIndex(index: Int, baseHz: Double = DEFAULT_BASE_FREQUENCY): LuliOutcome {
            if (!validBase(baseHz)) {
                return LuliOutcome.Rejected("基准频率非法：须为有限正数，收到 $baseHz")
            }
            val entry = INDEX_BY[index]
                ?: return LuliOutcome.Rejected("律序号越界：$index 不在 0..${COUNT - 1}")
            return resolve(entry, baseHz)
        }

        /**
         * 按律名取一律。空串、空白、未登记律名落拒绝；不做形近猜测与就近择一。
         * @param name 律名（如「黄钟」「林钟」）；首尾空白裁剪后查表。
         * @param baseHz 基准频率，缺省相对口径兜底。
         */
        fun byName(name: String, baseHz: Double = DEFAULT_BASE_FREQUENCY): LuliOutcome {
            if (!validBase(baseHz)) {
                return LuliOutcome.Rejected("基准频率非法：须为有限正数，收到 $baseHz")
            }
            val key = name.trim()
            if (key.isEmpty()) {
                return LuliOutcome.Rejected("律名为空串")
            }
            val entry = NAME_BY[key]
                ?: return LuliOutcome.Rejected("律名未登记：$key")
            return resolve(entry, baseHz)
        }

        /**
         * 生律序列：从黄钟起，依隔八相生顺位展开（先损后益、上下交替）。
         * 返回顺序即生律次序，非律序；调用方需音高排序时用 [entries]。
         */
        fun generationSequence(): List<LuliEntry> =
            (0 until COUNT).map { rank -> GEN_RANK_BY.getValue(rank) }

        /**
         * 隔八相生下一律：取该律生律顺位的下一位，满周环回黄钟。
         * 序号越界落拒绝；环绕不视为非法——十二律本为循环相生。
         */
        fun nextAfter(index: Int): LuliOutcome {
            val entry = INDEX_BY[index]
                ?: return LuliOutcome.Rejected("律序号越界：$index 不在 0..${COUNT - 1}")
            val nextRank = (entry.generationRank + 1) % COUNT
            val next = GEN_RANK_BY.getValue(nextRank)
            val wrapped = entry.generationRank == COUNT - 1
            return LuliOutcome.Resolved(
                entry = next,
                baseFrequency = DEFAULT_BASE_FREQUENCY,
                absoluteFrequency = next.ratio,
                note = if (wrapped) "已绕一周，回指黄钟" else "",
            )
        }

        /**
         * 按生律步号取律。步号 0..11 解得；≥12 判已绕满一周，按环内位回指并落
         * [LuliOutcome.Cycled]（三分损益不闭合，第十三律非清黄钟）；负步号落拒绝。
         */
        fun atGenerationStep(step: Int): LuliOutcome {
            if (step < 0) {
                return LuliOutcome.Rejected("生律步号为负：$step")
            }
            if (step < COUNT) {
                val entry = GEN_RANK_BY.getValue(step)
                return LuliOutcome.Resolved(
                    entry = entry,
                    baseFrequency = DEFAULT_BASE_FREQUENCY,
                    absoluteFrequency = entry.ratio,
                    note = "",
                )
            }
            val wrappedRank = step % COUNT
            val entry = GEN_RANK_BY.getValue(wrappedRank)
            return LuliOutcome.Cycled(
                wrappedStep = step,
                entry = entry,
                note = "第 $step 步已绕满十二律一周；三分损益不闭合，回指环内第 $wrappedRank 位",
            )
        }

        /**
         * 任意整数序号环绕取律：负数与超界按模 12 归正，供连续多次取律压测；
         * 稳定序与 [byIndex] 环内位一致，不抛异常。严格越界判定仍走 [byIndex]。
         */
        fun indexCyclic(raw: Int): Int = ((raw % COUNT) + COUNT) % COUNT

        /** 五音反查：正声五音各配一律；返回环内条目，不返 null。 */
        fun toneEntry(tone: Tone): LuliEntry =
            TABLE.first { it.tone == tone }

        /** 十二平均律同位半音频率比（仅偏差对照，不用于生律）。 */
        fun averageTemperamentRatio(index: Int): Double = 2.0.pow(index.toDouble() / COUNT)

        /** 全表与平均律的最大绝对偏差条目（偏差音分，取绝对值最大者）。 */
        fun maxAverageDeviation(): Pair<String, Double> {
            var worst = TABLE[0]
            for (entry in TABLE) {
                if (abs(entry.avgDeviationCents) > abs(worst.avgDeviationCents)) {
                    worst = entry
                }
            }
            return worst.name to worst.avgDeviationCents
        }

        /** 单条解得装配：绝对频率 = 基准 × 归一八度比；注记兜底口径。 */
        private fun resolve(entry: LuliEntry, baseHz: Double): LuliOutcome {
            val fallback = baseHz == DEFAULT_BASE_FREQUENCY
            return LuliOutcome.Resolved(
                entry = entry,
                baseFrequency = baseHz,
                absoluteFrequency = baseHz * entry.ratio,
                note = baseNote(baseHz, fallback),
            )
        }
    }
}
