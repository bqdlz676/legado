package io.legado.app.core.dedupe

import kotlin.math.abs

/**
 * 章节正文内容指纹去重（纯规则内核，零平台依赖）。
 *
 * 为什么归 core：新章入库前与已有章节库做「重复 / 近重复 / 新增」判定，是零平台依赖的
 * 文本相似度规则，可在纯 JVM 下单测；本件不持有 `Paint`、不读时钟、不读全局状态，
 * 不 import `android.*`、`androidx.*` 与 `io.legado.app.ui.*`（纯度闸
 * `data_scripts/check-core-purity.py` 机械判红）。网络抓取、章节落库、归并写表归接线层，
 * 本件只对已经摘出来的正文本出封闭判定结论。
 *
 * 〔口径冻结〕
 * - 分词按 [GRAM_SIZE] 字滑窗成 n-gram；去噪只保留字母 / 数字（含汉字），空白与标点一律剔除。
 * - 每个 gram 用自实现 FNV-1a 64 位哈希（不用平台 `hashCode`，它跨实现不保证稳定）；
 *   位加权累加权重 = gram 出现次数，逐位正负累计得出 64 位 simhash 指纹。
 * - 判定阈值集中在此件：汉明距离 0 完全重复；1..[NEAR_DUP_MAX_DISTANCE] 近重复；
 *   超出阈值判新增。多项命中取距离最小者，同距取库中原序号小者，留痕到 [MatchTrace]。
 * - 任何残缺 / 非法输入（空正文、去噪后为空、过短、库超量、库内 id 重复）一律落封闭
 *   [DedupeDecision] 分支；禁 `null` 兜底、禁静默降级、禁空白态。
 */
object ContentFingerprint {

    /**
     * n-gram 窗口宽度（字）。
     *
     * 依据：2-gram 保留相邻二字的局部语序，单字 gram 会把高频常用字权重压垮指纹区分度；
     * 窗口大小集中此处定义，分支内不散落魔法数。
     */
    const val GRAM_SIZE: Int = 2

    /**
     * 近重复汉明距离上限（含本值）。
     *
     * 依据：64 位指纹上距离 1~3 对应少量 gram 被改写 / 增删，属同一章节的小修订；
     * 超过 3 位翻转即视为文本已显著不同。阈值集中此处，调参只改这一处。
     */
    const val NEAR_DUP_MAX_DISTANCE: Int = 3

    /**
     * 参与判定的最短去噪后字数（含本值为可判）。
     *
     * 依据：短于 16 字的样本 gram 太少，指纹位被偶然重合主导，近重复判定不可靠；
     * 过短仍照算指纹返回，只是不进库比对，避免把碎片章误并进长章。
     */
    const val MIN_BODY_LENGTH: Int = 16

    /**
     * 章节库规模上限（条）。
     *
     * 依据：逐条 O(N) 比对在超大库上会放大扫描成本；超过上限整版拒绝交接线层分批 / 建索引，
     * 本件不在内部做近似抽样降级。
     */
    const val MAX_LIBRARY_SIZE: Int = 20000

    /**
     * FNV-1a 64 位初始偏移基线（FNV 规范常数；改动即历史指纹全部失效，禁调）。
     *
     * 以有符号长整型补码书写：原值 14695981039346656037 超 Long 正值域，低 64 位补码为
     * -3750763034362895579；长整型乘 / 异或按低 64 位回绕，与无符号 64 位结果逐位一致。
     */
    private const val FNV_OFFSET_BASIS: Long = -3750763034362895579L

    /** FNV-1a 64 位质数（FNV 规范常数；改动即指纹口径漂移，禁调）。 */
    private const val FNV_PRIME: Long = 1099511628211L

    /** 指纹位宽：64 位，与长整型位宽一致；位下标 0..63。 */
    private const val FINGERPRINT_BITS: Int = 64

    /** 十六进制指纹串位宽：64 位 = 16 个十六进制字符，补零到固定长度便于回源核对。 */
    private const val HEX_WIDTH: Int = 16

    /**
     * 章节指纹双形态：长整型位串 + 十六进制串。
     *
     * 为什么双形态：长整型供位运算 / 距离计算，十六进制串供落表键与日志回源；两者由同一
     * 位串派生，不允许分别传入导致口径漂移。
     *
     * @param value 64 位指纹位串（有符号长整型；位语义与无符号一致）。
     * @param valueHex 小写十六进制串，固定 [HEX_WIDTH] 位补零。
     */
    data class Fingerprint(val value: Long, val valueHex: String) {

        companion object {
            /** 由长整型位串派生双形态指纹；内部工厂，外部不得绕过它手拼 hex。 */
            internal fun of(value: Long): Fingerprint {
                val hex = value.toULong().toString(16).padStart(HEX_WIDTH, '0')
                return Fingerprint(value, hex)
            }
        }
    }

    /**
     * 库内已有章节条目（不可变纯数据；比对函数只读它，不就地改字段）。
     *
     * @param id 接线层给的稳定章节标识；同库内不允许重复，重复落 [DedupeDecision.DuplicateLibraryId]。
     * @param body 章节正文（不含标题）；去噪后为空的条目不参与比对。
     */
    data class LibraryEntry(val id: String, val body: String)

    /**
     * 命中留痕：归并到哪一条保留项、库中原序号、汉明距离与差异 gram 数。
     *
     * 为什么留痕：归并不是黑盒，接线层要能按保留项 id 与原序号回源核对本次判定依据。
     *
     * @param retainedId 被归并到的库内保留项 id。
     * @param libraryIndex 保留项在入参库中的原序号（0 起始，与入参顺序一致）。
     * @param hammingDistance 两指纹汉明距离（不同位个数，0..64）。
     * @param gramDiffCount 差异 gram 数：gram 多重集合对称差大小（两侧计数差绝对值之和）。
     */
    data class MatchTrace(
        val retainedId: String,
        val libraryIndex: Int,
        val hammingDistance: Int,
        val gramDiffCount: Int,
    )

    /**
     * 去重判定封闭结果：重复 / 近重复 / 新增三态加四类边界态，穷尽无遗漏。
     *
     * 为什么 sealed：边界不写进类型就一定会漏成 `null` 或静默降级；接线层按分支穷尽处理。
     */
    sealed class DedupeDecision {

        /** 本次新章指纹；无正文态为 `null`，其余态均带双形态指纹。 */
        abstract val fingerprint: Fingerprint?

        /** 完全重复：与库中保留项指纹逐位相同（汉明距离 0）。 */
        data class ExactDuplicate(
            override val fingerprint: Fingerprint,
            val match: MatchTrace,
        ) : DedupeDecision()

        /** 近重复：汉明距离 1..[NEAR_DUP_MAX_DISTANCE]，距离与差异 gram 数见 [match]。 */
        data class NearDuplicate(
            override val fingerprint: Fingerprint,
            val match: MatchTrace,
        ) : DedupeDecision()

        /** 新增：与库中所有条目距离均超阈值；空库也落本态。 */
        data class NewChapter(override val fingerprint: Fingerprint) : DedupeDecision()

        /** 无正文：原文为空或去噪（去空白 / 标点）后为空；不产指纹，不参与比对。 */
        data class NoBody(val reason: String) : DedupeDecision() {
            override val fingerprint: Fingerprint? = null
        }

        /** 过短不判：去噪后字数 < [MIN_BODY_LENGTH]；指纹照算返回，仅不做库比对。 */
        data class TooShort(
            override val fingerprint: Fingerprint,
            val cleanedLength: Int,
            val reason: String,
        ) : DedupeDecision()

        /** 库超量拒绝：库规模 > [MAX_LIBRARY_SIZE]；不逐条比对，防大库扫描失控。 */
        data class LibraryOverflow(val size: Int, val reason: String) : DedupeDecision() {
            override val fingerprint: Fingerprint? = null
        }

        /** 库内重复：库中存在重复 id；归并保留项无法确定，整版拒绝交接线层先清库。 */
        data class DuplicateLibraryId(val duplicatedIds: List<String>, val reason: String) : DedupeDecision() {
            override val fingerprint: Fingerprint? = null
        }
    }

    /**
     * 对正文单独算 64 位 simhash 指纹。
     *
     * 为什么暴露单算入口：过短态、入库前预计算指纹、回源核对都需要只出指纹不碰库；
     * 纯函数、确定性，同一正文两次调用结果逐位一致。
     */
    fun fingerprint(body: String): Fingerprint {
        val clean = normalize(body)
        return Fingerprint.of(simhash(gramWeights(clean)))
    }

    /**
     * 把新章节与章节库比对，出封闭判定结论。
     *
     * 校验顺序（前置闸在前，任一闸命中即返回，不继续往下扫库）：
     * 库超量 → 库内 id 重复 → 新章无正文 → 新章过短 → 逐条比对。
     * 纯函数：不读网络、不读写存储、不改入参；同一入参两次调用结论逐字段一致。
     *
     * @param newBody 待判新章正文（不含标题）。
     * @param library 已有章节库；顺序即原序号，0 起始。
     */
    fun dedupe(newBody: String, library: List<LibraryEntry>): DedupeDecision {
        if (library.size > MAX_LIBRARY_SIZE) {
            return DedupeDecision.LibraryOverflow(
                size = library.size,
                reason = "章节库规模 ${library.size} 超过上限 $MAX_LIBRARY_SIZE，拒绝逐条比对",
            )
        }

        val duplicatedIds = library
            .groupingBy { it.id }
            .eachCount()
            .filterValues { count -> count > 1 }
            .keys
            .sorted()
        if (duplicatedIds.isNotEmpty()) {
            return DedupeDecision.DuplicateLibraryId(
                duplicatedIds = duplicatedIds,
                reason = "库内存在重复章节 id：$duplicatedIds；请先清库再比对",
            )
        }

        val clean = normalize(newBody)
        if (clean.isEmpty()) {
            return DedupeDecision.NoBody("正文为空或去噪（去空白 / 标点）后为空，无可判指纹")
        }

        val weights = gramWeights(clean)
        val fp = Fingerprint.of(simhash(weights))
        if (clean.length < MIN_BODY_LENGTH) {
            return DedupeDecision.TooShort(
                fingerprint = fp,
                cleanedLength = clean.length,
                reason = "去噪后字数 ${clean.length} 短于下限 $MIN_BODY_LENGTH，过短不判",
            )
        }

        if (library.isEmpty()) {
            return DedupeDecision.NewChapter(fp)
        }

        var best: MatchTrace? = null
        for ((index, entry) in library.withIndex()) {
            val entryClean = normalize(entry.body)
            if (entryClean.isEmpty()) continue // 库条目去噪后为空：自身应在入库前被无正文态拦下，本条不参与比对
            val entryWeights = gramWeights(entryClean)
            val entryFp = simhash(entryWeights)
            val distance = hammingDistance(fp.value, entryFp)
            val diffCount = gramDiffCount(weights, entryWeights)
            val candidate = MatchTrace(entry.id, index, distance, diffCount)
            best = pickBetter(best, candidate)
        }

        val matched = best ?: return DedupeDecision.NewChapter(fp)
        return when {
            matched.hammingDistance == 0 -> DedupeDecision.ExactDuplicate(fp, matched)
            matched.hammingDistance <= NEAR_DUP_MAX_DISTANCE -> DedupeDecision.NearDuplicate(fp, matched)
            else -> DedupeDecision.NewChapter(fp)
        }
    }

    /**
     * 候选择优：距离小者优先；同距取库中原序号小者。
     *
     * 为什么单独抽出：择优规则是归并口径的核心，单独成函数便于单测与后续调参。
     */
    private fun pickBetter(current: MatchTrace?, candidate: MatchTrace): MatchTrace {
        if (current == null) return candidate
        return when {
            candidate.hammingDistance < current.hammingDistance -> candidate
            candidate.hammingDistance == current.hammingDistance &&
                candidate.libraryIndex < current.libraryIndex -> candidate
            else -> current
        }
    }

    /** 去噪：只保留字母 / 数字（含汉字），剔除空白与标点；全角 / 半角字母数字按原字符保留，不做归一。 */
    private fun normalize(body: String): String = body.filter { it.isLetterOrDigit() }

    /** gram 频次表：滑窗切 [GRAM_SIZE] 字 gram，权重 = gram 出现次数；去噪后不足一个 gram 返空表。 */
    private fun gramWeights(clean: String): Map<String, Int> {
        if (clean.length < GRAM_SIZE) return emptyMap()
        val counts = HashMap<String, Int>()
        for (i in 0..clean.length - GRAM_SIZE) {
            val gram = clean.substring(i, i + GRAM_SIZE)
            counts[gram] = (counts[gram] ?: 0) + 1
        }
        return counts
    }

    /** FNV-1a 64 位哈希：逐字符异或再乘质数；自实现以保证跨平台 / 跨版本稳定，不用平台 hashCode。 */
    private fun fnv1a64(gram: String): Long {
        var hash = FNV_OFFSET_BASIS
        for (ch in gram) {
            hash = hash xor ch.code.toLong()
            hash = hash * FNV_PRIME
        }
        return hash
    }

    /**
     * 位加权累加得 simhash：每个 gram 按频次权重逐位累加，位累计 > 0 置 1，否则置 0。
     *
     * 权重口径集中在 [gramWeights]（出现次数）；累加器用长整型，频次为正、计数可累加。
     */
    private fun simhash(weights: Map<String, Int>): Long {
        val accumulator = Array(FINGERPRINT_BITS) { 0L }
        for ((gram, count) in weights) {
            val hash = fnv1a64(gram)
            for (bit in 0 until FINGERPRINT_BITS) {
                val sign = if ((hash ushr bit) and 1L == 1L) count else -count
                accumulator[bit] += sign
            }
        }
        var fingerprint = 0L
        for (bit in 0 until FINGERPRINT_BITS) {
            if (accumulator[bit] > 0) {
                fingerprint = fingerprint or (1L shl bit)
            }
        }
        return fingerprint
    }

    /** 汉明距离：两指纹异或后逐位统计 1 的个数；手算位循环，不依赖版本相关位计数扩展。 */
    private fun hammingDistance(left: Long, right: Long): Int {
        var x = left xor right
        var distance = 0
        while (x != 0L) {
            distance += (x and 1L).toInt()
            x = x ushr 1
        }
        return distance
    }

    /** 差异 gram 数：gram 多重集合对称差大小，并集上逐 gram 取两侧计数差绝对值之和。 */
    private fun gramDiffCount(left: Map<String, Int>, right: Map<String, Int>): Int {
        val keys = left.keys + right.keys
        return keys.sumOf { gram ->
            abs(left.getOrDefault(gram, 0) - right.getOrDefault(gram, 0))
        }
    }
}
