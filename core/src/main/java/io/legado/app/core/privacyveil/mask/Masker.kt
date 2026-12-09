package io.legado.app.core.privacyveil.mask

/**
 * 遮蔽串构造与替换纯规则内核（纯 JVM，零平台依赖）。
 *
 * 为什么归 core：遮蔽是给定原文、区间与遮蔽串后的确定性文本变换，同输入两次调用逐字一致；
 * 不读系统钟、不引时钟库、不触 IO、不持随机，时间戳由 [atMs] 入参传入，便于离线重放。
 *
 * 〔口径冻结〕
 * - 全部按码点（code point）切分与替换：全角字、emoji、代理对不被拦腰截断。
 * - 遮蔽串为空串时退化为定长圆点 [FALLBACK_DOT]；纯空白 / 不可见串判非法，避免与原文混淆。
 * - 头尾保留量之和 ≥ 原文码点数时整串遮蔽，不越界、不抛异常；负值保留量判非法。
 * - 多段区间先归一（逆序交换、越界钳制、零长剔除），再按起点排序、重叠 / 相接合并；
 *   乱序与重叠不报错，越界钳制到有效范围，钳制条数计入 [MaskResult.Masked.clampedSpans]。
 */
object Masker {

    /** 空遮蔽串的退化占位圆点：定长逐码点铺，保证遮蔽段长度可辨。 */
    private const val FALLBACK_DOT = "•"

    /**
     * 头尾遮蔽：保留头部 [keepHead] 个码点与尾部 [keepTail] 个码点，其余逐码点替换为 [token]。
     * 适用条件：原文非空白；遮蔽串非纯空白；头尾保留量非负。
     */
    fun maskHeadTail(
        raw: String,
        keepHead: Int,
        keepTail: Int,
        token: String,
        atMs: Long,
    ): MaskResult {
        if (keepHead < 0 || keepTail < 0) {
            return MaskResult.SpanInvalid("头尾保留量不能为负：head=$keepHead, tail=$keepTail")
        }
        val codePoints = raw.codePointArray()
        val n = codePoints.size
        // 头尾重叠：合起来已覆盖整串，整串遮蔽，不做会越界的区间切分。
        val span = if (keepHead + keepTail >= n) {
            MaskSpan(0, n)
        } else {
            MaskSpan(keepHead, n - keepTail)
        }
        return build(raw, listOf(span), token, atMs)
    }

    /**
     * 多段遮蔽：按区间列表逐码点替换；区间乱序、重叠、越界各自归一后再替换。
     * 适用条件：原文非空白；遮蔽串非纯空白；区间列表归一后至少覆盖一个码点。
     */
    fun maskSpans(
        raw: String,
        spans: List<MaskSpan>,
        token: String,
        atMs: Long,
    ): MaskResult = build(raw, spans, token, atMs)

    /** 共用装配：源串与遮蔽串校验 → 区间归一合并 → 按码点逐位拼接。 */
    private fun build(
        raw: String,
        rawSpans: List<MaskSpan>,
        token: String,
        atMs: Long,
    ): MaskResult {
        if (raw.isBlank()) {
            return MaskResult.SourceBlank("待遮蔽文本为空或全空白，无可遮蔽内容")
        }
        val codePoints = raw.codePointArray()
        val n = codePoints.size

        val resolved = resolveToken(token)
            ?: return MaskResult.TokenInvalid(
                "遮蔽串为纯空白 / 不可见字符，无法与原文区分：'$token'",
            )

        val norm = normalize(rawSpans, n)
        if (norm.merged.isEmpty()) {
            return MaskResult.SpanInvalid(norm.invalidReason)
        }

        val masked = BooleanArray(n)
        var maskedCount = 0
        for (span in norm.merged) {
            for (i in span.start until span.end) {
                if (!masked[i]) {
                    masked[i] = true
                    maskedCount++
                }
            }
        }

        val output = StringBuilder(n)
        for (i in 0 until n) {
            if (masked[i]) output.append(resolved) else output.appendCodePoint(codePoints[i])
        }
        return MaskResult.Masked(
            output = output.toString(),
            maskedCodePoints = maskedCount,
            spans = norm.merged,
            clampedSpans = norm.clampedCount,
            atMs = atMs,
        )
    }

    /** 遮蔽串归一：空串退化为圆点；纯空白判非法；其余原样保留。 */
    private fun resolveToken(token: String): String? = when {
        token.isEmpty() -> FALLBACK_DOT
        token.isBlank() -> null
        else -> token
    }

    /** 区间归一结果：合并后区间、被钳制条数、无有效段时的原因。 */
    private data class Norm(
        val merged: List<MaskSpan>,
        val clampedCount: Int,
        val invalidReason: String,
    )

    /** 归一：逆序交换 → 整体越界剔除 → 边界钳制 → 零长剔除 → 排序 → 重叠 / 相接合并。 */
    private fun normalize(spans: List<MaskSpan>, n: Int): Norm {
        if (spans.isEmpty()) {
            return Norm(emptyList(), 0, "区间列表为空，没有可遮蔽段")
        }
        val kept = mutableListOf<MaskSpan>()
        var clamped = 0
        for (span in spans) {
            // 逆序归一：先取上下界，再交换方向，保证后续区间方向一致。
            val lo = minOf(span.start, span.end)
            val hi = maxOf(span.start, span.end)
            // 整体越界：整段落在串外，剔除留待原因统计，不参与合并。
            if (hi <= 0 || lo >= n) continue
            val clampedStart = lo.coerceIn(0, n)
            val clampedEnd = hi.coerceIn(0, n)
            if (clampedStart >= clampedEnd) continue // 钳制后零长，剔除
            if (clampedStart != lo || clampedEnd != hi) clamped++
            kept += MaskSpan(clampedStart, clampedEnd)
        }
        if (kept.isEmpty()) {
            return Norm(emptyList(), clamped, "全部区间零长 / 越界，无有效遮蔽段（共入参 ${spans.size} 条）")
        }
        val sorted = kept.sortedWith(compareBy({ it.start }, { it.end }))
        val merged = mutableListOf<MaskSpan>()
        var cursor = sorted.first()
        for (next in sorted.drop(1)) {
            // 相接（next.start <= cursor.end）并入；半开口径下相接段之间无未遮蔽码点。
            if (next.start <= cursor.end) {
                cursor = MaskSpan(cursor.start, maxOf(cursor.end, next.end))
            } else {
                merged += cursor
                cursor = next
            }
        }
        merged += cursor
        return Norm(merged, clamped, "")
    }
}

/**
 * 逐码点拆串：遮蔽必须按码点切，按 UTF-16 char 切会把代理对（emoji、生僻字）劈成两个乱码。
 * 为什么不用 String.codePoints().boxed()：这里只要 int 数组，toArray 少一层装箱。
 */
// 保持 internal 而非 private：MaskerTest 需要核对码点级长度守恒口径
internal fun String.codePointArray(): IntArray = codePoints().toArray()
