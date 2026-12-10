package io.legado.app.core.lang

/**
 * 数字区间表达式解析纯 JVM 内核（纯规则、零平台依赖、确定性；不读配置 / 时钟 / 网络 /
 * 资源文件；同输入两次调用逐字段一致，结论按扫描序排列，不依赖哈希序）。
 *
 * 〔职责〕只接受「数字 + 单一连接符 + 数字」三段式：在连接符封闭集内定位唯一连接符，
 * 两侧分别取端点值；端点降序只打 [NumeralRangeState.Parsed.needsReversal] 标记，不擅自
 * 交换两端；连接符重复、端点相等按显式拒绝落 [NumeralRangeState.Rejected]。
 *
 * 〔端点取值口径〕纯阿拉伯数字由本件按字符映射自算；含中文数字的端点走既有
 * [NumeralNormalizer] 的单值口径——只读调用其 `normalize`，不改归一表、不改其文件；
 * 归一后成品须为纯数字串方可取值，否则落 [NumeralRangeRejectReason.ENDPOINT_NOT_NUMERAL]。
 *
 * 〔规格锚点〕端点上限与片段长度上限在 `docs/落文-规格切片/` 与
 * `docs/落文-原文/落文-原文-04-八项新功能.md` 中均无区间表达式条文命中（已实读 grep
 * 「区间 / 范围 / 页码 / 章回 / 上限」）；原文 :206-207 的 `range` 样例为注释字符偏移
 * `[0, 120]`、`[120, 280]`，是偏移区间而非表达式端点，不构成端点上限条文。属兜底口径：
 * [MAX_ENDPOINT_VALUE] 对齐 [NumeralNormalizer.MAX_SUPPORTED_DIGITS] 的万级以内口径
 * （core/src/main/java/io/legado/app/core/lang/NumeralNormalizer.kt:31，0–99999）；
 * [MAX_FRAGMENT_LENGTH] 取 32，覆盖两端各万级中文数字写法与稀疏空白余量，超长按畸形
 * 片段拒绝。
 *
 * 〔分工口径〕单值中文数字归一归 [NumeralNormalizer]；字符偏移 / 进度闭区间的算术合并
 * 归 `core/compute/NumericAggregates.kt`；本件不改写任何字符、不做单位换算、不做区间并集，
 * 只给三段式结构判定结论。
 */
object NumeralRangeParser {

    /** 端点取值上限（兜底口径，对齐 NumeralNormalizer 万级以内）：端点值 > 此值落超上限拒绝。 */
    const val MAX_ENDPOINT_VALUE: Int = 99_999

    /** 片段长度上限（兜底口径，规格无条文）：原始输入字符数 > 此值落超长拒绝，不截断继续解析。 */
    const val MAX_FRAGMENT_LENGTH: Int = 32

    /** 连接符封闭集：码点 → 种类；全角波浪号与半角同种同值。 */
    private val CONNECTORS: Map<Char, NumeralRangeConnector> = mapOf(
        '-' to NumeralRangeConnector.HYPHEN,
        '~' to NumeralRangeConnector.TILDE,
        '～' to NumeralRangeConnector.TILDE,
        '到' to NumeralRangeConnector.CHINESE_TO,
        '至' to NumeralRangeConnector.CHINESE_ZHI,
    )

    /** 负号起头字符集：半角减号、数学减号 U+2212、连接号 U+2013；命中即端点为负拒绝。 */
    private val MINUS_SIGNS: Set<Char> = setOf('-', '−', '–')

    /**
     * 解析主入口：纯函数；[raw] 为待解析区间片段。
     *
     * @return 空片段 / 超长 / 无连接符 / 连接符重复 / 端点非数字 / 端点为负 / 端点超上限 /
     *   端点相等落 [NumeralRangeState.Rejected]；其余落 [NumeralRangeState.Parsed]。
     */
    fun parse(raw: String): NumeralRangeState {
        val events = mutableListOf<NumeralRangeEvent>()

        if (raw.isEmpty()) {
            val detail = "片段为空，无可解析区间，拒绝解析"
            events.add(NumeralRangeEvent.Rejected(NumeralRangeRejectReason.EMPTY_FRAGMENT, detail))
            return NumeralRangeState.Rejected(
                raw, NumeralRangeRejectReason.EMPTY_FRAGMENT, detail, events.toList(),
            )
        }
        if (raw.length > MAX_FRAGMENT_LENGTH) {
            val detail = "片段 ${raw.length} 字符 > 上限 $MAX_FRAGMENT_LENGTH，拒绝解析"
            events.add(NumeralRangeEvent.Rejected(NumeralRangeRejectReason.FRAGMENT_OVERLONG, detail))
            return NumeralRangeState.Rejected(
                raw, NumeralRangeRejectReason.FRAGMENT_OVERLONG, detail, events.toList(),
            )
        }

        val connectorIndexes = raw.mapIndexedNotNull { index, ch ->
            when (ch) {
                // 段首负号（紧跟另一连接符）不算连接符，交给端点负号判定。
                '-' -> {
                    val prev = raw.getOrNull(index - 1)
                    if (prev != null && prev in CONNECTORS.keys) null else index to NumeralRangeConnector.HYPHEN
                }
                else -> CONNECTORS[ch]?.let { index to it }
            }
        }

        if (connectorIndexes.isEmpty()) {
            val detail = "片段「$raw」未命中任何连接符（- / ~ / ～ / 到 / 至），三段式不成立"
            events.add(NumeralRangeEvent.Rejected(NumeralRangeRejectReason.NO_CONNECTOR, detail))
            return NumeralRangeState.Rejected(
                raw, NumeralRangeRejectReason.NO_CONNECTOR, detail, events.toList(),
            )
        }
        if (connectorIndexes.size > 1) {
            val detail = "片段「$raw」出现 ${connectorIndexes.size} 处连接符，连接符重复，三段式不成立"
            events.add(NumeralRangeEvent.Rejected(NumeralRangeRejectReason.CONNECTOR_REPEATED, detail))
            return NumeralRangeState.Rejected(
                raw, NumeralRangeRejectReason.CONNECTOR_REPEATED, detail, events.toList(),
            )
        }

        val (connectorIndex, connector) = connectorIndexes.single()
        events.add(NumeralRangeEvent.ConnectorMatched(connector, connectorIndex))

        val leftSegment = raw.substring(0, connectorIndex).trim()
        val rightSegment = raw.substring(connectorIndex + 1).trim()

        val startOutcome = resolveEndpoint(leftSegment)
        val endOutcome = resolveEndpoint(rightSegment)

        val start = when (startOutcome) {
            is EndpointOutcome.Ok -> startOutcome.endpoint
            is EndpointOutcome.Failed -> return reject(raw, startOutcome.reason, startOutcome.detail, events)
        }
        val end = when (endOutcome) {
            is EndpointOutcome.Ok -> endOutcome.endpoint
            is EndpointOutcome.Failed -> return reject(raw, endOutcome.reason, endOutcome.detail, events)
        }

        events.add(NumeralRangeEvent.EndpointRecorded(NumeralRangeEndpointRole.START, start))
        events.add(NumeralRangeEvent.EndpointRecorded(NumeralRangeEndpointRole.END, end))

        if (start.value == end.value) {
            val detail = "端点相等（${start.value} == ${end.value}），退化为单点，不构成跨度区间"
            events.add(NumeralRangeEvent.Rejected(NumeralRangeRejectReason.ENDPOINTS_EQUAL, detail))
            return NumeralRangeState.Rejected(
                raw, NumeralRangeRejectReason.ENDPOINTS_EQUAL, detail, events.toList(),
            )
        }

        val needsReversal = start.value > end.value
        return NumeralRangeState.Parsed(
            start = start,
            end = end,
            connector = connector,
            needsReversal = needsReversal,
            original = raw,
            events = events.toList(),
        )
    }

    /** 拒绝收口：统一追加拒绝事件并回 [NumeralRangeState.Rejected]。 */
    private fun reject(
        raw: String,
        reason: NumeralRangeRejectReason,
        detail: String,
        events: MutableList<NumeralRangeEvent>,
    ): NumeralRangeState.Rejected {
        events.add(NumeralRangeEvent.Rejected(reason, detail))
        return NumeralRangeState.Rejected(raw, reason, detail, events.toList())
    }

    /**
     * 端点取值（内部口径，供同包单测直达）：先判负号，再按是否含中文数字分流；
     * 含中文走 [NumeralNormalizer] 单值归一，纯阿拉伯本件自算；成品非纯数字串落非数字拒绝。
     */
    internal fun resolveEndpoint(segment: String): EndpointOutcome {
        if (segment.isEmpty()) {
            return EndpointOutcome.Failed(
                NumeralRangeRejectReason.ENDPOINT_NOT_NUMERAL,
                "连接符侧端点为空，无法取值",
            )
        }
        if (segment.first() in MINUS_SIGNS) {
            return EndpointOutcome.Failed(
                NumeralRangeRejectReason.ENDPOINT_NEGATIVE,
                "端点「$segment」以负号起头，本件只表非负序号 / 页码跨度",
            )
        }

        val hasChinese = segment.any { NumeralNormalizer.isNumeralChar(it) }
        val revised = if (hasChinese) {
            when (val normalized = NumeralNormalizer.normalize(segment)) {
                is NumeralState.Converted -> normalized.text
                is NumeralState.NoConversion -> normalized.text
                is NumeralState.Rejected -> return EndpointOutcome.Failed(
                    NumeralRangeRejectReason.ENDPOINT_NOT_NUMERAL,
                    "端点「$segment」中文数字归一失败：${normalized.detail}",
                )
            }
        } else {
            segment
        }

        if (!revised.all { it in '0'..'9' }) {
            return EndpointOutcome.Failed(
                NumeralRangeRejectReason.ENDPOINT_NOT_NUMERAL,
                "端点「$segment」归一后为「$revised」，含非数字字符",
            )
        }
        val value = revised.toIntOrNull()
            ?: return EndpointOutcome.Failed(
                NumeralRangeRejectReason.ENDPOINT_NOT_NUMERAL,
                "端点「$segment」取值溢出整数范围，无法解析",
            )
        if (value > MAX_ENDPOINT_VALUE) {
            return EndpointOutcome.Failed(
                NumeralRangeRejectReason.ENDPOINT_EXCEEDED,
                "端点值 $value 超过上限 $MAX_ENDPOINT_VALUE，超出万级以内口径",
            )
        }
        return EndpointOutcome.Ok(NumeralRangeEndpoint(original = segment, value = value, arabicOnly = !hasChinese))
    }

    /** 端点解析结果封闭集：取值成功 / 失败（失败带拒绝原因与人话说明）。 */
    internal sealed interface EndpointOutcome {

        /** 取值成功：[endpoint] 为端点记录。 */
        data class Ok(val endpoint: NumeralRangeEndpoint) : EndpointOutcome

        /** 取值失败：[reason] 为拒绝原因，[detail] 为人话说明。 */
        data class Failed(
            val reason: NumeralRangeRejectReason,
            val detail: String,
        ) : EndpointOutcome
    }
}
