package io.legado.app.core.preset

/**
 * 排版预设四层叠合解析器（纯 JVM 内核，零平台依赖）。为什么归 core：绘制之前把「默认预设 →
 * 设备档覆盖 → 用户全局覆盖 → 单书覆盖」四层叠成一棵最终参数树，标出每个参数来自哪一层、被覆盖
 * 几次；本件只算参数与一致性收束，不测量屏幕、不绘制、不读写存储、不取网。不 import `android.*`、
 * `androidx.*` 与 `io.legado.app.ui.*`（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 口径冻结：四层顺序 [PresetLayer.DEFAULT] → [PresetLayer.DEVICE] → [PresetLayer.USER] →
 * [PresetLayer.BOOK]，上层非空覆盖下层，`null` 表示「不覆盖」而非 0；被覆盖下层值不进结果但计入
 * 被覆盖次数。收束：行距 ≥ 字号 × [LINE_HEIGHT_MIN_RATIO]，段距 ≥ [PARAGRAPH_SPACING_MIN]，
 * 页边距 ≥ [MARGIN_MIN] 且左右合计 ≤ [MIN_USABLE_WIDTH] × [SIDE_MARGIN_MAX_RATIO]，越界按最近
 * 合法值收束并留痕。边界落封闭 [PresetDecision]：四层全空 / 字号非法 / 设备档非法 / 背景缺失兜底；
 * 禁 `null`、禁静默降级、禁空白态。纯函数确定性：不读时钟、不改入参、不依赖遍历序，同入参两次逐字段一致。
 */
object TypesetPresetResolver {

    /** 字号合法下限（不含本值；必须 > 此值）。原文未给下限，0 为兜底闸，拦住负字号与零字号。 */
    const val FONT_SIZE_MIN: Double = 0.0

    /** 字号合法上限（含本值）；超过即判字号非法。上限集中此处，分支内不散落魔法数。 */
    const val FONT_SIZE_MAX: Double = 200.0

    /** 行距相对字号的最小倍数：行距 ≥ 字号 × 此倍数；低于此值按字号 × 倍数收束并留痕。任务口径 1.0。 */
    const val LINE_HEIGHT_MIN_RATIO: Double = 1.0

    /** 段距合法下限（含本值）；负值按 0 收束并留痕。 */
    const val PARAGRAPH_SPACING_MIN: Double = 0.0

    /** 页边距合法下限（含本值）；负值按 0 收束并留痕。 */
    const val MARGIN_MIN: Double = 0.0

    /** 最小可用宽（px，兜底）：左右边距合计不得超过此宽的 [SIDE_MARGIN_MAX_RATIO]。原文未给宽值，360.0 兜底。 */
    const val MIN_USABLE_WIDTH: Double = 360.0

    /** 左右边距合计占最小可用宽的最大比例（含本值）；超过即等比缩到上限并留痕。 */
    const val SIDE_MARGIN_MAX_RATIO: Double = 0.6

    /** 规格默认字号（sp），出自 `docs/落文-规格切片/切片-09-阅读页竖排.md:7`「字号：18sp」；仅作默认层构造参照。 */
    const val SPEC_DEFAULT_FONT_SIZE: Double = 18.0

    /** 规格默认行距倍数，出自 `docs/落文-规格切片/切片-09-阅读页竖排.md:7`「行距 = 字号 × 1.8」；仅作参照。 */
    const val SPEC_DEFAULT_LINE_HEIGHT_RATIO: Double = 1.8

    /** 规格默认正文字体族，出自 `docs/落文-规格切片/切片-09-阅读页竖排.md:7`「正文 Noto Serif SC（思源宋体）」。 */
    const val SPEC_DEFAULT_FONT_FAMILY: String = "Noto Serif SC"

    /** 兜底背景：四层都未给背景时使用，出自 `docs/落文-规格切片/切片-09-阅读页竖排.md:7`「纸张底 #F7F1E6」；兜底同时落背景缺失态留痕。 */
    val FALLBACK_BACKGROUND: Background = Background.PAPER

    /** 叠合层级封闭枚举：顺序即覆盖优先级，DEFAULT 最底、BOOK 最高；枚举 + when 穷尽拦住漏分支。 */
    enum class PresetLayer {
        /** 默认预设：最低层，规格基线值所在。 */
        DEFAULT,

        /** 设备档覆盖：按低 / 中 / 高机型档位给出的覆盖值。 */
        DEVICE,

        /** 用户全局覆盖：用户在设置里对全书生效的排版偏好。 */
        USER,

        /** 单书覆盖：仅对当前这一本书生效，优先级最高。 */
        BOOK,
    }

    /** 设备档封闭三态：低 / 中 / 高；未知档位字符串解析失败即落设备档非法态。 */
    enum class DeviceTier {
        /** 低档机型：偏保守的字号与间距。 */
        LOW,

        /** 中档机型：均衡档。 */
        MID,

        /** 高档机型：可承载更宽松的排版。 */
        HIGH;

        public companion object {
            /** 按档位 id 解析；大小写不敏感；`null` / 空白视为未指定，识别失败返 `null` 由上层判非法。 */
            fun parse(id: String?): DeviceTier? {
                if (id.isNullOrBlank()) return null
                return entries.firstOrNull { it.name.equals(id.trim(), ignoreCase = true) }
            }
        }
    }

    /** 背景枚举封闭态：纸张 / 墨色 / 夜色 / 绢褐；缺省兜底取 [FALLBACK_BACKGROUND]。 */
    enum class Background {
        /** 宣纸底（规格 #F7F1E6），缺省兜底背景。 */
        PAPER,

        /** 墨色底：深墨反白阅读。 */
        INK,

        /** 夜色底：低亮夜间模式。 */
        NIGHT,

        /** 绢褐底：暖褐仿古绢面。 */
        SEPIA,
    }

    /**
     * 单层排版快照（不可变纯数据；`null` 字段表示该层对此参数「不覆盖」，不是 0）。
     * 数值单位：字号 / 行距 / 字距 / 段距 / 缩进为 sp，边距为 px；背景为枚举，字体族为名串。
     */
    data class TypesetLayer(
        val fontSize: Double? = null,
        val lineHeight: Double? = null,
        val letterSpacing: Double? = null,
        val paragraphSpacing: Double? = null,
        val indent: Double? = null,
        val marginLeft: Double? = null,
        val marginRight: Double? = null,
        val marginTop: Double? = null,
        val marginBottom: Double? = null,
        val background: Background? = null,
        val fontFamily: String? = null,
    )

    /** 单个最终参数解析结果：取值、来源层、被覆盖次数、是否被收束、留痕说明；兜底/未提供时值可为 `null`。 */
    data class ResolvedParam<T>(
        val value: T?,
        val source: PresetLayer?,
        val overriddenCount: Int,
        val clamped: Boolean,
        val note: String?,
    )

    /** 单条覆盖 / 收束 / 兜底留痕：层级、参数名、动作、细节；排版不是黑盒，接线层按此回源核对。 */
    data class PresetTrace(
        val layer: PresetLayer?,
        val paramName: String,
        val action: String,
        val detail: String,
    )

    /** 叠合完成的最终参数树：八个排版维度（边距拆左右上下）逐项带来源与留痕，traces 按发生序排列。 */
    data class ResolvedTypeset(
        val fontSize: ResolvedParam<Double>,
        val lineHeight: ResolvedParam<Double>,
        val letterSpacing: ResolvedParam<Double>,
        val paragraphSpacing: ResolvedParam<Double>,
        val indent: ResolvedParam<Double>,
        val marginLeft: ResolvedParam<Double>,
        val marginRight: ResolvedParam<Double>,
        val marginTop: ResolvedParam<Double>,
        val marginBottom: ResolvedParam<Double>,
        val background: ResolvedParam<Background>,
        val fontFamily: ResolvedParam<String>,
        val traces: List<PresetTrace>,
    )

    /** 解析判定封闭结果：成功态 + 四类边界态，穷尽无遗漏；边界不写进类型就会漏成 `null` 或静默降级。 */
    sealed class PresetDecision {

        /** 解析成功：四层叠合与一致性收束完毕，最终参数树见 [resolved]。 */
        data class Resolved(val resolved: ResolvedTypeset) : PresetDecision()

        /** 无参数态：四层快照所有字段全为 `null`；无可叠合内容，不产参数树。 */
        data class Empty(val reason: String) : PresetDecision()

        /** 字号非法态：叠合字号 ≤ [FONT_SIZE_MIN] 或 > [FONT_SIZE_MAX]；整版拒绝，交接线层修值。 */
        data class FontSizeInvalid(val size: Double?, val reason: String) : PresetDecision()

        /** 设备档非法态：档位标识无法解析为 [DeviceTier] 三态之一；整版拒绝，交接线层修档位。 */
        data class DeviceTierInvalid(val tierId: String?, val reason: String) : PresetDecision()

        /** 背景缺失态：四层都未给背景；用 [FALLBACK_BACKGROUND] 兜底并留痕，其余参数照常叠合在 [resolved] 回传。 */
        data class BackgroundMissing(
            val resolved: ResolvedTypeset,
            val fallback: Background,
            val reason: String,
        ) : PresetDecision()
    }

    /**
     * 四层叠合入口：把默认 / 设备档 / 用户全局 / 单书四层快照解析成最终参数树。
     * 校验顺序（前置闸在前，任一命中即返回）：设备档可解析 → 四层非全空 → 字号合法 → 叠合 + 收束 → 背景兜底。
     * 纯函数：不读网络、不读写存储、不改入参；同一入参两次调用逐字段一致。
     */
    fun resolve(
        defaultLayer: TypesetLayer,
        deviceTierId: String?,
        deviceLayer: TypesetLayer?,
        userLayer: TypesetLayer,
        bookLayer: TypesetLayer,
    ): PresetDecision {
        // 闸一：设备档可解析。非空标识识别不出三态之一即整版拒绝。
        val tier = DeviceTier.parse(deviceTierId)
        if (!deviceTierId.isNullOrBlank() && tier == null) {
            return PresetDecision.DeviceTierInvalid(
                tierId = deviceTierId,
                reason = "设备档标识「$deviceTierId」无法识别为 LOW / MID / HIGH 之一",
            )
        }

        // 参与叠合的四层快照；档位未指定时设备层缺席，其余三层照常。
        val layers: List<Pair<PresetLayer, TypesetLayer?>> = buildList {
            add(PresetLayer.DEFAULT to defaultLayer)
            if (tier != null) add(PresetLayer.DEVICE to deviceLayer)
            add(PresetLayer.USER to userLayer)
            add(PresetLayer.BOOK to bookLayer)
        }

        // 闸二：四层全空 → 无参数态。
        if (allFieldsNull(layers)) {
            return PresetDecision.Empty("四层排版快照所有字段均为 null，无可叠合参数")
        }

        val traces = ArrayList<PresetTrace>()

        // 逐参数叠合：取最高层非空值，统计被覆盖的下层非空个数。
        val fontSize = choose(layers, TypesetLayer::fontSize, traces, "字号")
        val lineHeight = choose(layers, TypesetLayer::lineHeight, traces, "行距")
        val letterSpacing = choose(layers, TypesetLayer::letterSpacing, traces, "字距")
        val paragraphSpacing = choose(layers, TypesetLayer::paragraphSpacing, traces, "段距")
        val indent = choose(layers, TypesetLayer::indent, traces, "首行缩进")
        val marginLeft = choose(layers, TypesetLayer::marginLeft, traces, "左边距")
        val marginRight = choose(layers, TypesetLayer::marginRight, traces, "右边距")
        val marginTop = choose(layers, TypesetLayer::marginTop, traces, "上边距")
        val marginBottom = choose(layers, TypesetLayer::marginBottom, traces, "下边距")
        val background = choose(layers, TypesetLayer::background, traces, "背景")
        val fontFamily = choose(layers, TypesetLayer::fontFamily, traces, "字体族")

        // 闸三：字号合法。叠合值 ≤0 或 >200 整版拒绝，不在半收束状态上返回。
        val sizeValue = fontSize.value
        if (sizeValue == null || sizeValue <= FONT_SIZE_MIN || sizeValue > FONT_SIZE_MAX) {
            return PresetDecision.FontSizeInvalid(
                size = sizeValue,
                reason = "字号 $sizeValue 不在合法区间 ($FONT_SIZE_MIN, $FONT_SIZE_MAX] 内",
            )
        }

        // 一致性收束：行距 ≥ 字号 × 1.0；段距 / 边距 ≥ 0；左右合计 ≤ 60% 最小可用宽。
        val clampedLineHeight = clampLineHeight(lineHeight, sizeValue, traces)
        val clampedParagraph = clampNonNegative(paragraphSpacing, "段距", PARAGRAPH_SPACING_MIN, traces)
        val clampedMargins = clampSideMargins(marginLeft, marginRight, traces)
        val clampedTop = clampNonNegative(marginTop, "上边距", MARGIN_MIN, traces)
        val clampedBottom = clampNonNegative(marginBottom, "下边距", MARGIN_MIN, traces)

        // 背景：四层都未给 → 兜底 PAPER，落背景缺失态；否则取叠合值。
        val resolvedBackground: ResolvedParam<Background>
        if (background.value == null) {
            traces.add(
                PresetTrace(
                    layer = null,
                    paramName = "背景",
                    action = "fallback",
                    detail = "四层均未给背景，兜底为 $FALLBACK_BACKGROUND",
                ),
            )
            resolvedBackground = ResolvedParam(
                value = FALLBACK_BACKGROUND,
                source = null,
                overriddenCount = background.overriddenCount,
                clamped = false,
                note = "背景缺失，兜底 $FALLBACK_BACKGROUND",
            )
        } else {
            resolvedBackground = background.toResolvedParam()
        }

        val resolved = ResolvedTypeset(
            fontSize = fontSize.toResolvedParam(),
            lineHeight = clampedLineHeight,
            letterSpacing = letterSpacing.toResolvedParam(),
            paragraphSpacing = clampedParagraph,
            indent = indent.toResolvedParam(),
            marginLeft = clampedMargins.first,
            marginRight = clampedMargins.second,
            marginTop = clampedTop,
            marginBottom = clampedBottom,
            background = resolvedBackground,
            fontFamily = fontFamily.toResolvedParam(),
            traces = traces.toList(),
        )

        return if (background.value == null) {
            PresetDecision.BackgroundMissing(
                resolved = resolved,
                fallback = FALLBACK_BACKGROUND,
                reason = "四层均未给背景，已兜底为 $FALLBACK_BACKGROUND 并留痕",
            )
        } else {
            PresetDecision.Resolved(resolved)
        }
    }

    /** 叠合中间产物：最终取值、来源层、被覆盖次数。 */
    private data class Chosen<T>(
        val value: T?,
        val source: PresetLayer?,
        val overriddenCount: Int,
    ) {
        /** 转公开参数态；是否钳位 / 兜底由调用方按分支标注。 */
        fun asResolved(clamped: Boolean = false, note: String? = null): ResolvedParam<T> =
            ResolvedParam(value = value, source = source, overriddenCount = overriddenCount, clamped = clamped, note = note)
    }

    /** 未走收束档位的叠合结果原样落 [ResolvedParam]：clamped=false，无额外留痕。 */
    private fun <T> Chosen<T>.toResolvedParam(): ResolvedParam<T> =
        ResolvedParam(value, source, overriddenCount, clamped = false, note = null)

    /** 按层序取某参数最高层非空值；每出现一次更高层非空覆盖已有非空，计数 +1 并留痕；`null` 不计覆盖。 */
    private fun <T> choose(
        layers: List<Pair<PresetLayer, TypesetLayer?>>,
        pick: (TypesetLayer) -> T?,
        traces: ArrayList<PresetTrace>,
        paramName: String,
    ): Chosen<T> {
        var last: T? = null
        var lastLayer: PresetLayer? = null
        var overridden = 0
        for ((layer, snap) in layers) {
            if (snap == null) continue
            val v = pick(snap)
            if (v != null) {
                if (last != null) {
                    overridden++
                    traces.add(PresetTrace(layer, paramName, "override", "覆盖下层 $lastLayer 的值"))
                }
                last = v
                lastLayer = layer
            }
        }
        return Chosen(last, lastLayer, overridden)
    }

    /** 判断四层快照是否所有字段全为 `null`；全空即无参数态。 */
    private fun allFieldsNull(layers: List<Pair<PresetLayer, TypesetLayer?>>): Boolean {
        for ((_, snap) in layers) {
            if (snap == null) continue
            if (snap.fontSize != null || snap.lineHeight != null || snap.letterSpacing != null ||
                snap.paragraphSpacing != null || snap.indent != null || snap.marginLeft != null ||
                snap.marginRight != null || snap.marginTop != null || snap.marginBottom != null ||
                snap.background != null || snap.fontFamily != null
            ) return false
        }
        return true
    }

    /** 行距收束：< 字号 × [LINE_HEIGHT_MIN_RATIO] 时拉到下限并留痕；未提供原样返回。 */
    private fun clampLineHeight(
        chosen: Chosen<Double>,
        fontSize: Double,
        traces: ArrayList<PresetTrace>,
    ): ResolvedParam<Double> {
        val v = chosen.value
        if (v == null) {
            return ResolvedParam(null, chosen.source, chosen.overriddenCount, clamped = false, note = null)
        }
        val floor = fontSize * LINE_HEIGHT_MIN_RATIO
        if (v < floor) {
            traces.add(
                PresetTrace(chosen.source, "行距", "clamp", "行距 $v 低于下限 $floor（字号 × $LINE_HEIGHT_MIN_RATIO），收束到 $floor"),
            )
            return ResolvedParam(floor, chosen.source, chosen.overriddenCount, clamped = true, "行距按字号下限收束")
        }
        return ResolvedParam(v, chosen.source, chosen.overriddenCount, clamped = false, note = null)
    }

    /** 非负收束：值 < 下限（0）时拉到下限并留痕；未提供原样返回。用于段距与上下边距。 */
    private fun clampNonNegative(
        chosen: Chosen<Double>,
        paramName: String,
        floor: Double,
        traces: ArrayList<PresetTrace>,
    ): ResolvedParam<Double> {
        val v = chosen.value
        if (v == null) {
            return ResolvedParam(null, chosen.source, chosen.overriddenCount, clamped = false, note = null)
        }
        if (v < floor) {
            traces.add(PresetTrace(chosen.source, paramName, "clamp", "$paramName $v 低于下限 $floor，收束到 $floor"))
            return ResolvedParam(floor, chosen.source, chosen.overriddenCount, clamped = true, "$paramName 按非负下限收束")
        }
        return ResolvedParam(v, chosen.source, chosen.overriddenCount, clamped = false, note = null)
    }

    /** 左右边距收束：各自先非负；合计 > 最小可用宽 × 60% 时等比缩到上限并留痕；未提供侧按 0 计合计。 */
    private fun clampSideMargins(
        left: Chosen<Double>,
        right: Chosen<Double>,
        traces: ArrayList<PresetTrace>,
    ): Pair<ResolvedParam<Double>, ResolvedParam<Double>> {
        var l = left.value ?: MARGIN_MIN
        var r = right.value ?: MARGIN_MIN
        var lClamped = false
        var rClamped = false

        if (left.value != null && l < MARGIN_MIN) {
            traces.add(PresetTrace(left.source, "左边距", "clamp", "左边距 $l 低于下限 $MARGIN_MIN，收束到 $MARGIN_MIN"))
            l = MARGIN_MIN
            lClamped = true
        }
        if (right.value != null && r < MARGIN_MIN) {
            traces.add(PresetTrace(right.source, "右边距", "clamp", "右边距 $r 低于下限 $MARGIN_MIN，收束到 $MARGIN_MIN"))
            r = MARGIN_MIN
            rClamped = true
        }

        val cap = MIN_USABLE_WIDTH * SIDE_MARGIN_MAX_RATIO
        val sum = l + r
        if (sum > cap && sum > 0.0) {
            val factor = cap / sum
            val lScaled = l * factor
            val rScaled = r * factor
            traces.add(
                PresetTrace(
                    layer = null,
                    paramName = "左右边距",
                    action = "clamp",
                    detail = "左右合计 $sum 超上限 $cap（最小可用宽 $MIN_USABLE_WIDTH × $SIDE_MARGIN_MAX_RATIO），等比缩到 $lScaled / $rScaled",
                ),
            )
            return Pair(
                ResolvedParam(lScaled, left.source, left.overriddenCount, clamped = true, "左右合计超限，等比收束"),
                ResolvedParam(rScaled, right.source, right.overriddenCount, clamped = true, "左右合计超限，等比收束"),
            )
        }

        val leftParam = ResolvedParam(if (left.value == null) null else l, left.source, left.overriddenCount, lClamped, if (lClamped) "左边距按非负下限收束" else null)
        val rightParam = ResolvedParam(if (right.value == null) null else r, right.source, right.overriddenCount, rClamped, if (rClamped) "右边距按非负下限收束" else null)
        return Pair(leftParam, rightParam)
    }
}
