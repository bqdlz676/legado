package io.legado.app.core.lang

/**
 * 括号层级配对与嵌套深度校验纯 JVM 内核（纯规则、零平台依赖、确定性；不读配置 / 时钟 /
 * 网络 / 资源文件；同输入两次调用逐字段一致，结论按扫描序排列，不依赖哈希序）。
 *
 * 〔职责〕逐码点扫描圆 / 方 / 花 / 书名号四类括号：全角半角同种归一配对；跨种错配计为
 * 未闭合并定位错配闭括号；栈空闭括号记入多余闭合；深度超上限立即停止并回报已达深度；
 * 未闭合与多余闭合合计超上限落拒绝态。位置一律用码点下标，emoji 等补充平面字符不挤压
 * 后续下标。
 *
 * 〔规格锚点〕深度上限、未配对上限在 `docs/落文-规格切片/` 与
 * `docs/规格-功能与交互底层-统一.md` 中均无括号嵌套条文命中（已实读 grep「括号 / 嵌套 /
 * 深度 / 未闭合」），属兜底口径：[MAX_DEPTH] 取 4，覆盖正文常见「外层括注 + 三层内套」，
 * 第五层起按畸形结构拒绝；[MAX_UNPAIRED] 取 8，少量笔误级未配对留痕交上层复核，超过
 * 视为结构性残缺。文本硬上限沿用同包 [TextNormalizer] 的 `MAX_INPUT_LENGTH`
 * （core/src/main/java/io/legado/app/core/lang/TextNormalizer.kt:59，2_000_000 字符），
 * 与正文清洗同一 stage、同量级。
 *
 * 〔分工口径〕标点宽归一归 [PunctWidthNormalizer]；繁简异体归一归 [TextNormalizer] /
 * [VariantGlyphNormalizer]；竖排连排占位压缩归 `core/compute/VerticalPunctuationCompress.kt`；
 * 本件不改写任何字符、不压缩标点、不做繁简转换，只给配对与深度判定结论。
 */
object BracketNestChecker {

    /** 嵌套深度上限（兜底口径，规格无条文）：恰为 4 层放行，第 5 层入栈即停止并拒绝。 */
    const val MAX_DEPTH: Int = 4

    /** 文本硬上限：码元数超过此值显式拒绝，不截断继续扫描（回源同包 TextNormalizer.kt:59）。 */
    const val MAX_INPUT_LENGTH: Int = 2_000_000

    /** 未配对数上限（兜底口径，规格无条文）：未闭合与多余闭合合计超过此值落结构性残缺拒绝。 */
    const val MAX_UNPAIRED: Int = 8

    /** 开括号表：码点 → 种类；全角半角同种同键值。 */
    private val OPENERS: Map<Int, BracketNestKind> = mapOf(
        '('.code to BracketNestKind.ROUND,
        '（'.code to BracketNestKind.ROUND,
        '['.code to BracketNestKind.SQUARE,
        '【'.code to BracketNestKind.SQUARE,
        '〔'.code to BracketNestKind.SQUARE,
        '{'.code to BracketNestKind.CURLY,
        '｛'.code to BracketNestKind.CURLY,
        '《'.code to BracketNestKind.BOOK_TITLE,
        '〈'.code to BracketNestKind.BOOK_TITLE,
    )

    /** 闭括号表：码点 → 种类；全角半角同种同键值。 */
    private val CLOSERS: Map<Int, BracketNestKind> = mapOf(
        ')'.code to BracketNestKind.ROUND,
        '）'.code to BracketNestKind.ROUND,
        ']'.code to BracketNestKind.SQUARE,
        '】'.code to BracketNestKind.SQUARE,
        '〕'.code to BracketNestKind.SQUARE,
        '}'.code to BracketNestKind.CURLY,
        '｝'.code to BracketNestKind.CURLY,
        '》'.code to BracketNestKind.BOOK_TITLE,
        '〉'.code to BracketNestKind.BOOK_TITLE,
    )

    /**
     * 校验主入口：纯函数；[raw] 为待校原文。
     *
     * @return 空串 / 超硬上限 / 深度超上限 / 未配对超上限落 [BracketNestState.Rejected]；
     *   其余落 [BracketNestState.Validated]，未闭合与多余闭合在阈值内一并留痕。
     */
    fun check(raw: String): BracketNestState {
        val events = mutableListOf<BracketNestEvent>()

        if (raw.isEmpty()) {
            val detail = "文本为空，无括号可校，拒绝校验"
            events.add(BracketNestEvent.Rejected(BracketNestRejectReason.EMPTY, detail))
            return BracketNestState.Rejected(
                raw, BracketNestRejectReason.EMPTY, detail, events.toList(),
            )
        }
        if (raw.length > MAX_INPUT_LENGTH) {
            val detail = "输入 ${raw.length} 字符 > 上限 $MAX_INPUT_LENGTH，拒绝校验"
            events.add(BracketNestEvent.Rejected(BracketNestRejectReason.OVERLONG, detail))
            return BracketNestState.Rejected(
                raw, BracketNestRejectReason.OVERLONG, detail, events.toList(),
            )
        }

        val stack = ArrayDeque<Pair<BracketNestKind, BracketNestMark>>()
        val extraClosed = mutableListOf<BracketNestMark>()
        val openCount = mutableMapOf<BracketNestKind, Int>()
        val closeCount = mutableMapOf<BracketNestKind, Int>()
        val matchedCount = mutableMapOf<BracketNestKind, Int>()
        BracketNestKind.values().forEach { kind ->
            openCount[kind] = 0
            closeCount[kind] = 0
            matchedCount[kind] = 0
        }

        var maxDepth = 0
        var cpIndex = 0
        var unit = 0

        while (unit < raw.length) {
            val code = raw.codePointAt(unit)
            val charCount = Character.charCount(code)
            val openerKind = OPENERS[code]
            val closerKind = CLOSERS[code]

            when {
                openerKind != null -> {
                    val mark = BracketNestMark(
                        openerKind, BracketNestRole.OPEN, cpIndex, String(Character.toChars(code)),
                    )
                    openCount[openerKind] = openCount.getValue(openerKind) + 1
                    stack.addLast(openerKind to mark)
                    val depth = stack.size
                    if (depth > maxDepth) maxDepth = depth
                    events.add(BracketNestEvent.Opened(mark, depth))
                    if (depth > MAX_DEPTH) {
                        val detail = "嵌套深度 $depth 超过上限 $MAX_DEPTH，立即停止扫描；已达深度 $depth"
                        events.add(BracketNestEvent.Rejected(BracketNestRejectReason.DEPTH_EXCEEDED, detail))
                        return BracketNestState.Rejected(
                            raw, BracketNestRejectReason.DEPTH_EXCEEDED, detail, events.toList(),
                        )
                    }
                }
                closerKind != null -> {
                    val mark = BracketNestMark(
                        closerKind, BracketNestRole.CLOSE, cpIndex, String(Character.toChars(code)),
                    )
                    closeCount[closerKind] = closeCount.getValue(closerKind) + 1
                    if (stack.isEmpty()) {
                        extraClosed.add(mark)
                        events.add(BracketNestEvent.ExtraClosed(mark))
                    } else {
                        val (topKind, topMark) = stack.last()
                        if (topKind == closerKind) {
                            stack.removeLast()
                            matchedCount[closerKind] = matchedCount.getValue(closerKind) + 1
                            events.add(BracketNestEvent.Closed(mark, topMark.index))
                        } else {
                            extraClosed.add(mark)
                            events.add(BracketNestEvent.Mismatched(mark, topKind))
                        }
                    }
                }
            }

            cpIndex += 1
            unit += charCount
        }

        val unclosed = stack.map { it.second }
        val unpaired = unclosed.size + extraClosed.size
        if (unpaired > MAX_UNPAIRED) {
            val detail = "未配对 $unpaired 处（未闭合 ${unclosed.size}、多余闭合 ${extraClosed.size}）" +
                "超过上限 $MAX_UNPAIRED，拒绝校验"
            events.add(BracketNestEvent.Rejected(BracketNestRejectReason.UNPAIRED_EXCEEDED, detail))
            return BracketNestState.Rejected(
                raw, BracketNestRejectReason.UNPAIRED_EXCEEDED, detail, events.toList(),
            )
        }

        val counts = BracketNestKind.values().associateWith { kind ->
            BracketNestKindCount(
                openCount.getValue(kind),
                closeCount.getValue(kind),
                matchedCount.getValue(kind),
            )
        }
        return BracketNestState.Validated(
            maxDepth, counts, unclosed, extraClosed.toList(), events.toList(),
        )
    }
}
