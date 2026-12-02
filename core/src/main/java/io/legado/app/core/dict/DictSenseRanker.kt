package io.legado.app.core.dict

/**
 * 字典义项排序与裁剪纯 JVM 内核（A 段纯新增，只落本文件与对应单测）。
 *
 * 为什么存在：一条词条常带多个义项——现代常用义、古籍旧义、生僻冷义混在原始数据里，
 * 若按原始次序直接贴给阅读层，最常用的意思可能排在古籍义之后，生僻义还会挤占篇幅。
 * 本件把一条词条的原始义项序列整理成「现代义优先、古籍义次之、生僻最后」的有序结论，
 * 并按单义项长度上限与总条数上限裁剪；每一条被剔除 / 截断 / 去重的义项都留痕、可回源
 * 原始下标，不静默丢数据。
 *
 * 〔分工边界〕
 * - 本件只做**义项排序、归一去重、长度 / 条数裁剪与留痕**；不解析字典原文、不查表、
 *   不做拼音 / 词性 / 例句加工。
 * - 既有 `app/help` 下 `ChineseDict` / `CompactDict` / `EnDict` 等字典件一律只读，
 *   本件不引用其内部符号；上游字典件把原始义项落成 [RawSense] 喂进来即可。
 *
 * 〔排序口径〕
 * 1. 三档：[SenseTier.MODERN]（档 0 现代义）/ [SenseTier.ANCIENT]（档 1 古籍义）/
 *    [SenseTier.OBSCURE]（档 2 生僻，需显式标记）；
 * 2. 档与档之间按档序排；同一档内保持原始次序（稳定排序，不改写同档先后）；
 * 3. 档位码不在 0/1/2 内（含 `null`）→ 整结论落 [SenseRankResult.IllegalTier]，不猜档位。
 *
 * 〔裁剪口径，两个上限集中在本件常量〕
 * - 单义项超 [MAX_SENSE_LENGTH] 字 → 截断到上限并标 [RankedSense.truncated]「截断」；
 * - 排序后总义项超 [MAX_SENSE_COUNT] 条 → 裁掉靠后的条目，落「超条数」留痕；
 * - 两类裁剪都保留 [RawSense.originalIndex]，可回源原始数据，不静默丢。
 *
 * 〔边界〕sealed 三态，禁 `null` / 静默降级 / 空白态：
 * - 输入空列表 → [SenseRankResult.Empty]「无释义」态；
 * - 义项文本全空白 → 剔入留痕清单、不占位；全部剔完仍落 [SenseRankResult.Empty]；
 * - 未知档位值 → [SenseRankResult.IllegalTier]；
 * - 归一后文本相同的重复义项 → 去重，保留档位优先级高者，其余留痕；
 * - 存活义项全部为生僻档 → 照常输出，置 [SenseRankResult.Ranked.allObscure] 提示位，
 *   不隐藏、不降级。
 *
 * 纯函数、确定性：同一输入两次调用结论逐字段一致；不联网、不读时钟、不持有可变状态，
 * 可并发调用。
 */
object DictSenseRanker {

    /** 单义项正文允许的最大字符数；超出截断并标「截断」，可回源原始下标。集中一处，改口径只改这里。 */
    const val MAX_SENSE_LENGTH: Int = 200

    /** 输出义项条数上限；超出按排序后次序裁掉，落「超条数」留痕。集中一处，改口径只改这里。 */
    const val MAX_SENSE_COUNT: Int = 8

    /**
     * 排序裁剪入口：把原始义项序列转为 sealed 结论。
     *
     * @param rawSenses 上游字典件落成的原始义项；[RawSense.originalIndex] 为回源下标
     * @return 三态之一：[SenseRankResult.Ranked] / [SenseRankResult.Empty] /
     *         [SenseRankResult.IllegalTier]
     */
    fun rank(rawSenses: List<RawSense>): SenseRankResult {
        if (rawSenses.isEmpty()) {
            return SenseRankResult.Empty(
                reason = "输入义项列表为空，无释义可排",
                droppedBlanks = emptyList(),
            )
        }

        // 先验档位：任一义项档位码非法即整态落「档位非法」，不猜意图、不降级成默认档。
        val offenses = rawSenses.mapNotNull { raw ->
            if (SenseTier.fromCode(raw.tierCode) == null) {
                TierOffense(originalIndex = raw.originalIndex, tierCode = raw.tierCode)
            } else {
                null
            }
        }
        if (offenses.isNotEmpty()) {
            return SenseRankResult.IllegalTier(offenses = offenses)
        }

        // 空白剔除法：归一后为空的条目不占位，逐条理入留痕，原始下标可回源。
        val blanks = mutableListOf<BlankDropped>()
        val alive = mutableListOf<NormalizedSense>()
        for (raw in rawSenses) {
            val normalized = normalizeText(raw.text)
            if (normalized.isEmpty()) {
                blanks += BlankDropped(originalIndex = raw.originalIndex, rawText = raw.text)
            } else {
                alive += NormalizedSense(
                    originalIndex = raw.originalIndex,
                    text = normalized,
                    tier = SenseTier.fromCode(raw.tierCode)!!,
                )
            }
        }

        if (alive.isEmpty()) {
            return SenseRankResult.Empty(
                reason = "全部义项文本归一后为空白，已逐条剔入留痕",
                droppedBlanks = blanks.toList(),
            )
        }

        // 归一去重：同文本保留档位优先级高者（档号小者）；同档保留首现者，留痕被去重条目。
        val dedupTrace = mutableListOf<DedupDropped>()
        val winners = LinkedHashMap<String, NormalizedSense>()
        for (sense in alive) {
            val kept = winners[sense.text]
            if (kept == null) {
                winners[sense.text] = sense
            } else {
                val winner = betterTier(kept, sense)
                val loser = if (winner === kept) sense else kept
                dedupTrace += DedupDropped(
                    duplicateIndex = loser.originalIndex,
                    keptIndex = winner.originalIndex,
                    normalizedText = sense.text,
                )
                winners[sense.text] = winner
            }
        }

        // 稳定排序：先按档序，档内按原始下标保序；不引入任何与输入无关的次序。
        val sorted = winners.values.sortedWith(
            compareBy({ it.tier.rank }, { it.originalIndex }),
        )

        // 单条长度裁剪：超上限截断并标「截断」，被截下标进留痕。
        val truncatedMarks = mutableListOf<Int>()
        val lengthCut = sorted.map { sense ->
            if (sense.text.length > MAX_SENSE_LENGTH) {
                truncatedMarks += sense.originalIndex
                RankedSense(
                    originalIndex = sense.originalIndex,
                    text = sense.text.substring(0, MAX_SENSE_LENGTH),
                    tier = sense.tier,
                    truncated = true,
                )
            } else {
                RankedSense(
                    originalIndex = sense.originalIndex,
                    text = sense.text,
                    tier = sense.tier,
                    truncated = false,
                )
            }
        }

        // 总条数裁剪：排序后超上限的靠后条目落「超条数」留痕，原始下标可回源。
        val overflowed: List<OverflowDropped>
        val kept: List<RankedSense>
        if (lengthCut.size > MAX_SENSE_COUNT) {
            kept = lengthCut.take(MAX_SENSE_COUNT)
            overflowed = lengthCut.drop(MAX_SENSE_COUNT).map {
                OverflowDropped(originalIndex = it.originalIndex, tier = it.tier)
            }
        } else {
            kept = lengthCut
            overflowed = emptyList()
        }

        val allObscure = kept.isNotEmpty() && kept.all { it.tier == SenseTier.OBSCURE }

        return SenseRankResult.Ranked(
            senses = kept,
            trace = RankTrace(
                droppedBlanks = blanks.toList(),
                deduplicated = dedupTrace.toList(),
                truncatedSenses = truncatedMarks.toList(),
                overflowedSenses = overflowed,
            ),
            allObscure = allObscure,
        )
    }

    /** 两候选同文本时选档位优先级高者（档号小者）；同档选原始下标小者（首现）。 */
    private fun betterTier(a: NormalizedSense, b: NormalizedSense): NormalizedSense {
        val byTier = compareBy<NormalizedSense> { it.tier.rank }
        val byIndex = compareBy<NormalizedSense> { it.originalIndex }
        return listOf(a, b).sortedWith(byTier.then(byIndex)).first()
    }

    /**
     * 文本归一：首尾空白裁掉、内部连续空白压成单个空格；`null` 按空串处理。
     * 为什么这样归一：去重只认表层写法差异，不改写字义、不做繁简 / 全半角折叠（那是
     * 检索层职责，本件不越界）；归一结果为空即判定为空白条目。
     */
    private fun normalizeText(raw: String?): String {
        if (raw == null) return ""
        return raw.trim().replace(Regex("\\s+"), " ")
    }

    /** 排序过程中的中间形态：档位已验明、文本已归一，仅本件内部使用。 */
    private data class NormalizedSense(
        val originalIndex: Int,
        val text: String,
        val tier: SenseTier,
    )
}

/**
 * 原始义项输入（上游字典件把一条词条的每个意思落成一条本记录）。
 *
 * @param originalIndex 在原始词条义项序列中的下标；全链路留痕与回源都靠它，不许重排后丢失
 * @param text 义项正文；`null` 或全空白按空白条目剔除并留痕
 * @param tierCode 档位码：0 现代义 / 1 古籍义 / 2 生僻；其余值（含 `null`）落「档位非法」态
 */
data class RawSense(
    val originalIndex: Int,
    val text: String?,
    val tierCode: Int?,
)

/**
 * 义项档位三档；`rank` 即排序优先级，数字小者排前。枚举集中一处，档位增减只改本件。
 */
enum class SenseTier(val rank: Int) {

    /** 现代常用义：档 0，最优先展示。 */
    MODERN(0),

    /** 古籍 / 旧词义：档 1，现代义之后。 */
    ANCIENT(1),

    /** 生僻冷义：档 2，需上游显式标记；排在最后，全档生僻时也不隐藏。 */
    OBSCURE(2);

    public companion object {

        /** 档位码 → 枚举；非法码（含 `null`）返回 `null`，由入口落「档位非法」态。 */
        fun fromCode(code: Int?): SenseTier? = when (code) {
            0 -> MODERN
            1 -> ANCIENT
            2 -> OBSCURE
            else -> null
        }
    }
}

/**
 * 排序裁剪结论（sealed 三态；调用方按态分支，不允许把任一态读成 `null` 或空列表兜底）。
 */
sealed interface SenseRankResult {

    /**
     * 无释义态：输入为空，或归一后义项全被空白剔除。带剔除留痕与原因，供上层提示，
     * 不返回空 list 让展示层自行猜。
     */
    data class Empty(
        val reason: String,
        val droppedBlanks: List<BlankDropped>,
    ) : SenseRankResult

    /**
     * 档位非法态：存在档位码不在 0/1/2 内的义项。逐条给原始下标与非法码，不猜意图、
     * 不默认成现代义；交上游修正数据源。
     */
    data class IllegalTier(
        val offenses: List<TierOffense>,
    ) : SenseRankResult

    /**
     * 排序裁剪成功态：有序义项序列 + 裁剪留痕 + 全生僻提示位。
     *
     * @param senses 排好序、裁过长度与条数的义项；顺序即展示顺序
     * @param trace 空白剔除 / 重复去重 / 单条截断 / 超条数裁剪四类留痕，均可回源原始下标
     * @param allObscure `true` 表示存活义项全部为生僻档；照常输出，仅置提示位不隐藏
     */
    data class Ranked(
        val senses: List<RankedSense>,
        val trace: RankTrace,
        val allObscure: Boolean,
    ) : SenseRankResult
}

/** 排序后的单条义项；文本已归一 / 截断，原始下标保留供回源。 */
data class RankedSense(

    /** 原始义项序列下标；被截断或被裁条目同样凭它回源原始数据。 */
    val originalIndex: Int,

    /** 归一后的义项正文；超 [DictSenseRanker.MAX_SENSE_LENGTH] 时为截断后的前缀。 */
    val text: String,

    /** 本条所属档位；排序展示与分组都认它。 */
    val tier: SenseTier,

    /** `true` 表示正文超长度上限被截断（标「截断」）；`false` 为原文未截。 */
    val truncated: Boolean,
)

/**
 * 裁剪留痕汇总：四类剔除 / 截断逐条可回源；成功态必带本对象，字段为空列表表示该类未发生。
 */
data class RankTrace(

    /** 归一后全空白、未占位的义项清单。 */
    val droppedBlanks: List<BlankDropped>,

    /** 归一后重复、被去重掉的义项清单（保留条目另记）。 */
    val deduplicated: List<DedupDropped>,

    /** 被单条长度截断的义项原始下标清单；对应条目在 [RankedSense.truncated] 标「截断」。 */
    val truncatedSenses: List<Int>,

    /** 超总条数上限被裁掉的义项清单；排序后靠后条目进本清单，不静默丢。 */
    val overflowedSenses: List<OverflowDropped>,
)

/** 空白剔除留痕：记录原始下标与原文（可能为 `null`），供上游核对是否脏数据。 */
data class BlankDropped(
    val originalIndex: Int,
    val rawText: String?,
)

/** 档位非法留痕：记录出问题的原始下标与非法档位码（含 `null`）。 */
data class TierOffense(
    val originalIndex: Int,
    val tierCode: Int?,
)

/** 重复去重留痕：被去掉的重复条目下标 + 保留条目下标 + 归一文本，可回源比对。 */
data class DedupDropped(
    val duplicateIndex: Int,
    val keptIndex: Int,
    val normalizedText: String,
)

/** 超条数裁剪留痕：被裁条目的原始下标与档位，供上游按需展开查看。 */
data class OverflowDropped(
    val originalIndex: Int,
    val tier: SenseTier,
)
