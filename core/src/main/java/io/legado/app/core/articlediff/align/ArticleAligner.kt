package io.legado.app.core.articlediff.align

/**
 * 正文段落级对齐纯 JVM 内核件：LCS（最长公共子序列）配对、空段跳过、超长段截断保护、
 * DP 规模上限兜底。
 *
 * 为什么归 core：给定两侧段落清单后，「哪一段对哪一段」是纯字符串规则计算；
 * 本件不读网络 / 存储、不起线程、不读系统钟（时间只从入参 [nowMs] 来）、
 * 不持有任何界面类型，也不做差异区间合并（归 hunk 子包）与结果归并（归 merge 子包）。
 *
 * 〔规模上限理由〕LCS 动态规划表为 n×m，内存与回表成本随段落数平方上涨；
 * [MAX_PARAGRAPHS] 封顶后单表最多 257×257 格，超出则改走顺序位置兜底对齐并标 [AlignResult.capped]，
 * 不抛异常、不静默截断输入，兜底结论仍可逐段回源。
 */
object ArticleAligner {

    /**
     * 参与 DP 的单侧最大段落数：256。
     * 为什么 256：256×256 = 65536 格，回表与比较成本可控；章节级正文远超此数时
     * 走位置兜底，避免整章长文把 DP 表撑到平方爆炸。
     */
    const val MAX_PARAGRAPHS: Int = 256

    /**
     * 单段参与比较前的最大字符数：2000。
     * 为什么截断保护：整章粘成一段的异常长段会拖垮逐字相等比较与配对留存；
     * 超长按前缀截断并标 [AlignPair.truncated]，截掉部分不参与 LCS，但留痕可复核。
     */
    const val MAX_PARAGRAPH_CHARS: Int = 2000

    /** 清洗后的段落条目：原序号、比较用文本、是否被截断。 */
    private data class CleanEntry(
        val index: Int,
        val text: String,
        val truncated: Boolean,
    )

    /**
     * 对齐主入口。纯函数：不改入参；同入参两次调用配对逐字段一致。
     *
     * @param left 左侧（基准稿）段落清单；空清单合法，产出空配对。
     * @param right 右侧（待校稿）段落清单。
     * @param nowMs 调用方传入的时间戳毫秒；本件只留存，不自行取钟。
     */
    fun align(left: List<String>, right: List<String>, nowMs: Long): AlignResult {
        val (leftClean, skippedLeft) = collect(left)
        val (rightClean, skippedRight) = collect(right)

        val capped = leftClean.size > MAX_PARAGRAPHS || rightClean.size > MAX_PARAGRAPHS
        val pairs = if (capped) positionalFallback(leftClean, rightClean) else lcsAlign(leftClean, rightClean)

        val truncatedCount = pairs.count { it.truncated }
        return AlignResult(
            pairs = pairs,
            skippedEmptyLeft = skippedLeft,
            skippedEmptyRight = skippedRight,
            truncatedCount = truncatedCount,
            capped = capped,
            nowMs = nowMs,
        )
    }

    /**
     * 清洗输入：空白段跳过并计数；超长段按前缀截断并标截断；其余保留原序号。
     * 为什么先清洗再入 DP：空段不承载正文语义，参与 LCS 只会配出无意义空对；
     * 截断在入 DP 前一次性完成，比较与留存口径一致。
     */
    private fun collect(input: List<String>): Pair<List<CleanEntry>, Int> {
        var blankCount = 0
        val entries = mutableListOf<CleanEntry>()
        input.forEachIndexed { index, raw ->
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) {
                blankCount++
                return@forEachIndexed
            }
            val truncated = trimmed.length > MAX_PARAGRAPH_CHARS
            val text = if (truncated) trimmed.substring(0, MAX_PARAGRAPH_CHARS) else trimmed
            entries.add(CleanEntry(index, text, truncated))
        }
        return entries to blankCount
    }

    /** LCS 动态规划配对：先填表求长度，再回表还原配对轨迹。 */
    private fun lcsAlign(a: List<CleanEntry>, b: List<CleanEntry>): List<AlignPair> {
        val n = a.size
        val m = b.size
        val dp = Array(n + 1) { IntArray(m + 1) }

        for (i in 1..n) {
            for (j in 1..m) {
                dp[i][j] = if (a[i - 1].text == b[j - 1].text) {
                    dp[i - 1][j - 1] + 1
                } else {
                    maxOf(dp[i - 1][j], dp[i][j - 1])
                }
            }
        }

        val buf = mutableListOf<AlignPair>()
        var i = n
        var j = m
        while (i > 0 || j > 0) {
            when {
                i > 0 && j > 0 && a[i - 1].text == b[j - 1].text -> {
                    val l = a[i - 1]
                    val r = b[j - 1]
                    buf.add(
                        AlignPair(
                            leftIndex = l.index,
                            rightIndex = r.index,
                            leftText = l.text,
                            rightText = r.text,
                            matched = true,
                            truncated = l.truncated || r.truncated,
                        ),
                    )
                    i--
                    j--
                }
                i > 0 && (j == 0 || dp[i - 1][j] >= dp[i][j - 1]) -> {
                    val l = a[i - 1]
                    buf.add(leftOnly(l))
                    i--
                }
                else -> {
                    val r = b[j - 1]
                    buf.add(rightOnly(r))
                    j--
                }
            }
        }
        return buf.asReversed()
    }

    /**
     * 规模上限兜底：按序号位置逐条配对，超出一侧的余下段记为该侧独有。
     * 为什么位置兜底：封顶后不再做平方 DP，但顺序仍是读者阅读顺序，逐段可对照；
     * 与 LCS 结果的差异由 [AlignResult.capped] 标记交接线层提示人工复核。
     */
    private fun positionalFallback(a: List<CleanEntry>, b: List<CleanEntry>): List<AlignPair> {
        val pairs = mutableListOf<AlignPair>()
        val common = minOf(a.size, b.size)
        for (k in 0 until common) {
            val l = a[k]
            val r = b[k]
            if (l.text == r.text) {
                pairs.add(
                    AlignPair(l.index, r.index, l.text, r.text, matched = true,
                        truncated = l.truncated || r.truncated),
                )
            } else {
                pairs.add(
                    AlignPair(l.index, r.index, l.text, r.text, matched = false,
                        truncated = l.truncated || r.truncated),
                )
            }
        }
        for (k in common until a.size) pairs.add(leftOnly(a[k]))
        for (k in common until b.size) pairs.add(rightOnly(b[k]))
        return pairs
    }

    /** 左侧独有配对：右侧序号记 -1，右侧文本置空串。 */
    private fun leftOnly(entry: CleanEntry) = AlignPair(
        leftIndex = entry.index,
        rightIndex = -1,
        leftText = entry.text,
        rightText = "",
        matched = false,
        truncated = entry.truncated,
    )

    /** 右侧独有配对：左侧序号记 -1，左侧文本置空串。 */
    private fun rightOnly(entry: CleanEntry) = AlignPair(
        leftIndex = -1,
        rightIndex = entry.index,
        leftText = "",
        rightText = entry.text,
        matched = false,
        truncated = entry.truncated,
    )
}
