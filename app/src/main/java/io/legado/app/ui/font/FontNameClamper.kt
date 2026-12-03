package io.legado.app.ui.font

/**
 * 字体名显示宽度裁剪器（WB254）：纯函数状态机，不读文件系统、不碰 Android、不读全局状态。
 *
 * 裁剪口径：
 *  - 逐字累加：按名称原序从左到右累加可见字符宽；可见宽 + 省略号宽 ≤ 可用宽则保留，否则落省略位；
 *  - 省略位：保留区右开下标 [FontNameClip.cutIndex]，上屏串 = 保留前缀 + [FontNameClipSpec.ELLIPSIS]；
 *  - 零宽 / 不可见字符不占宽：格式控制符（ZWSP U+200B、ZWNJ U+200C、ZWJ U+200D、
 *    WJ U+2060、BOM U+FEFF、软连字符 U+00AD、变体选择符 U+FE00–U+FE0F、C0/C1 控制符）
 *    计入保留个数但宽度强制为 0，探针给负宽也不据此拒绝；普通空白（空格等）按可见字符走探针宽；
 *  - 全角 / 零宽混排：全角字符宽取探针值（调用方按字形给 1 或 2 单位），零宽强制 0，
 *    累加顺序固定左 → 右，同输入两次调用结论逐字段一致。
 *
 * 〔分域 · W22〕本件只算名称截断：行框几何度量归 [PreviewMetricCalculator]，
 * 网格列数与分页归 [FontPreviewGridLayout]，注册表缓存编排归 [FontRegistry]，
 * 子集体积预算归 [FontSubsetBudgeter]，两件口径不互通。
 *
 * 校验顺序固定：可用宽闸 → 空名称闸 → 长度上限闸 → 字宽清单对齐闸 → 可见字宽闸 → 省略号宽闸；
 * 任一非法落 [FontNameClipState.Rejected] 并带非空原因，不按 0 / 默认值静默兜底。
 */
object FontNameClamper {

    /**
     * 状态迁移主入口：按事件在既有状态上推进，返回新的不可变状态。
     *
     * @param state 当前状态；首次裁剪传 [FontNameClipState.Idle]。
     * @param event 裁剪事件，见 [FontNameClipEvent]。
     * @return 迁移后的显式分型状态；非法输入不抛异常、不返回 `null`。
     */
    fun reduce(
        state: FontNameClipState,
        event: FontNameClipEvent,
    ): FontNameClipState = when (event) {
        is FontNameClipEvent.ClipRequested -> clip(
            name = event.name,
            availableWidth = event.availableWidth,
            ellipsisWidth = event.ellipsisWidth,
            charWidths = event.charWidths,
        )
    }

    /**
     * 裁剪主入口：按可用宽与逐字宽清单，判定整名适配或前缀省略。
     *
     * @param name 字体显示名称原串。
     * @param availableWidth 可用宽度（与字宽同口径单位）。
     * @param ellipsisWidth 省略记号占位宽。
     * @param charWidths 逐字宽清单，按下标对齐 [name]。
     * @return [FontNameClipState.Fitted] / [FontNameClipState.Clipped] /
     *   [FontNameClipState.Rejected]；不存在 `null`。
     */
    fun clip(
        name: String,
        availableWidth: Float,
        ellipsisWidth: Float,
        charWidths: List<Float>,
    ): FontNameClipState {
        val snapshot = FontNameClipInput(name, availableWidth, ellipsisWidth, charWidths)

        // 可用宽闸：≤ 0 时名称占格无定义，显式拒绝，不按 0 静默兜底。
        if (availableWidth <= 0f) {
            return reject(
                reason = ClipRejectReason.NON_POSITIVE_AVAILABLE_WIDTH,
                detail = "可用宽度为 $availableWidth（≤ 0），名称占格无定义；须上层回传有效正宽度",
                snapshot = snapshot,
            )
        }

        // 空名称闸：长度为零，无可裁剪对象，显式拒绝，不回落空白成功态。
        if (name.isEmpty()) {
            return reject(
                reason = ClipRejectReason.EMPTY_NAME,
                detail = "名称长度为 0：无可裁剪对象；须上层回传有效字体显示名称",
                snapshot = snapshot,
            )
        }

        // 长度上限闸：超 [FontNameClipSpec.MAX_NAME_CHARS] 疑名称串号，整条拒绝，不静默截到上限。
        if (name.length > FontNameClipSpec.MAX_NAME_CHARS) {
            return reject(
                reason = ClipRejectReason.NAME_ABOVE_UPPER_BOUND,
                detail = "名称长度 ${name.length} 超上限 ${FontNameClipSpec.MAX_NAME_CHARS}；" +
                    "须上层核对名称来源，不静默截断到上限",
                snapshot = snapshot,
            )
        }

        // 字宽清单对齐闸：清单长度与名称长度不齐时字宽无从逐字落位，显式拒绝。
        if (charWidths.size != name.length) {
            return reject(
                reason = ClipRejectReason.NON_POSITIVE_CHAR_WIDTH,
                detail = "字宽清单长度 ${charWidths.size} 与名称长度 ${name.length} 不齐；" +
                    "须上层按名称下标回传对齐的逐字宽",
                snapshot = snapshot,
            )
        }

        // 可见字宽闸：可见字符探针宽 ≤ 0 时占格无定义；零宽字符不参与本闸。
        name.forEachIndexed { index, ch ->
            if (!isZeroWidth(ch) && charWidths[index] <= 0f) {
                return reject(
                    reason = ClipRejectReason.NON_POSITIVE_CHAR_WIDTH,
                    detail = "下标 $index 可见字符「$ch」字宽 ${charWidths[index]}（≤ 0）；" +
                        "须上层回传正字宽，零宽字符须显式归入不可见集",
                    snapshot = snapshot,
                )
            }
        }

        // 省略号宽闸：省略记号非正或连自身都放不下时，保留区无从落位，显式拒绝。
        if (ellipsisWidth <= 0f || ellipsisWidth > availableWidth) {
            return reject(
                reason = ClipRejectReason.ELLIPSIS_WIDER_THAN_AVAILABLE,
                detail = "省略记号宽 $ellipsisWidth，可用宽 $availableWidth；" +
                    "记号非正或超可用宽，须上层放宽宽度或换窄记号",
                snapshot = snapshot,
            )
        }

        val totalVisibleWidth = visibleWidth(name, charWidths)
        val visibleCharCount = name.count { !isZeroWidth(it) }

        // 整名适配：可见累加宽未超可用宽，整名上屏，不加省略号。
        if (totalVisibleWidth <= availableWidth) {
            return FontNameClipState.Fitted(
                fit = FontNameFit(
                    name = name,
                    usedWidth = totalVisibleWidth,
                    visibleCharCount = visibleCharCount,
                ),
            )
        }

        // 前缀累加：左 → 右逐字保留；保留后须仍放得下省略号，放不下即落省略位。
        var accumulated = 0f
        var kept = 0
        val retained = StringBuilder()
        for (index in name.indices) {
            val ch = name[index]
            val width = if (isZeroWidth(ch)) 0f else charWidths[index]
            if (accumulated + width + ellipsisWidth > availableWidth) break
            retained.append(ch)
            accumulated += width
            kept = index + 1
        }

        val droppedCount = name.length - kept
        return FontNameClipState.Clipped(
            clip = FontNameClip(
                clippedName = retained.toString() + FontNameClipSpec.ELLIPSIS,
                keptCount = kept,
                droppedCount = droppedCount,
                cutIndex = kept,
                keptVisibleWidth = accumulated,
                ellipsisWidth = ellipsisWidth,
                usedWidth = accumulated + ellipsisWidth,
            ),
        )
    }

    /** 可见字符累加宽：零宽 / 不可见字符强制计 0，不读探针负宽。 */
    private fun visibleWidth(name: String, charWidths: List<Float>): Float {
        var total = 0f
        name.forEachIndexed { index, ch ->
            if (!isZeroWidth(ch)) total += charWidths[index]
        }
        return total
    }

    /**
     * 零宽 / 不可见字符判定：格式控制符与 C0/C1 控制符不计占宽；普通空格 U+0020 不在此集，
     * 按可见字符走探针宽。判定表封闭，新增不可见字符只改本函数与对应单测。
     */
    private fun isZeroWidth(ch: Char): Boolean = when (ch) {
        '\u200B', '\u200C', '\u200D', '\u2060', '\uFEFF', '\u00AD',
        in '\uFE00'..'\uFE0F' -> true
        else -> ch.code in 0x00..0x1F || ch.code in 0x7F..0x9F
    }

    /** 收口拒绝分支：统一构造 [FontNameClipState.Rejected]，保证原因与快照不丢字段。 */
    private fun reject(
        reason: ClipRejectReason,
        detail: String,
        snapshot: FontNameClipInput,
    ): FontNameClipState.Rejected = FontNameClipState.Rejected(
        reason = reason,
        detail = detail,
        snapshot = snapshot,
    )
}
