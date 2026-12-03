package io.legado.app.core.shelf

/**
 * 书架封面裁剪焦点偏移计算器（WB259，纯函数内核，零平台依赖）。
 *
 * 为什么存在：给定封面原始宽高、目标宽高比与焦点模式，本件沿被裁方向把等比窗口落到居中 / 顶（左）/
 * 底（右）/ 自定义份额位置，给出窗口起点、长度、方向与夹取标记。几何是纯算术，与解码 / 绘制 / 皮肤
 * 解耦，可被纯 JVM 单测逐边核对。
 *
 * 〔判定顺序（写死以保证确定性）〕原图宽闸 → 原图高闸 → 模式标识解析闸 → 目标比非正闸 →
 * 偏移负闸 → 偏移越界闸 → 极端比闸 → 份额落窗 → 出状态。任一非法输入提前落
 * [CoverFocusState.Rejected]，不继续算几何；份额越界拒绝而非静默夹到边界值。
 *
 * 〔纯性保证〕函数不读时钟 / 全局状态 / 集合遍历序，不产生副作用；同输入两次调用逐字段一致
 * （幂等、确定），结果不依赖 `hashCode` 序。core 零 `android.*` / `androidx.*` /
 * `io.legado.app.ui.*` import。
 *
 * 〔分域对照〕裁切矩形与圆角收窄归 [ShelfCoverCropper]；条目装填归 [ShelfRowPacker]；排序归
 * `core/sort/ShelfSortPlanner.kt`；网格内边距归未落库的 ShelfGridInsetFitter（待裁）。
 * 本件只算焦点窗口位置，不回填裁切矩形、不算分页排序、不推内边距。
 */
object CoverFocusFitter {

    /**
     * 类型安全入口：裁一路封面焦点结论。纯函数：同输入两次结果一致；不解码位图、不读平台状态。
     *
     * @param input 焦点输入（原图宽高 / 目标比 / 模式 / 偏移份额）
     * @return [CoverFocusState]：[CoverFocusState.Focused] / [CoverFocusState.Rejected] 两态之一
     */
    fun focus(input: CoverFocusInput): CoverFocusState = fit(
        sourceWidth = input.sourceWidth,
        sourceHeight = input.sourceHeight,
        targetRatio = input.targetRatio,
        mode = input.mode,
        focusOffset = input.focusOffset,
        modeToken = null,
    )

    /**
     * 字符串标识入口：标识先经 [CoverFocusMode.fromToken] 解析，解析不出落
     * [CoverFocusRejectReason.UNKNOWN_FOCUS_MODE]，不兜底成居中。
     */
    fun focusToken(
        modeToken: String,
        sourceWidth: Int,
        sourceHeight: Int,
        targetRatio: Double,
        focusOffset: Double,
    ): CoverFocusState = fit(
        sourceWidth = sourceWidth,
        sourceHeight = sourceHeight,
        targetRatio = targetRatio,
        mode = null,
        focusOffset = focusOffset,
        modeToken = modeToken,
    )

    /**
     * 按事件推进：[CoverFocusEvent.FocusRequested] 交 [focus]，[CoverFocusEvent.FocusTokenRequested]
     * 交 [focusToken]。本计算器无持久记忆，不维护跨请求状态；事件只携带本次请求输入。
     */
    fun reduce(event: CoverFocusEvent): CoverFocusState = when (event) {
        is CoverFocusEvent.FocusRequested -> focus(event.input)
        is CoverFocusEvent.FocusTokenRequested -> focusToken(
            modeToken = event.modeToken,
            sourceWidth = event.sourceWidth,
            sourceHeight = event.sourceHeight,
            targetRatio = event.targetRatio,
            focusOffset = event.focusOffset,
        )
    }

    /**
     * 统一裁决内核：[mode] 非空走类型安全口径，否则解析 [modeToken]。两入口共享同一套判定顺序，
     * 保证同数值输入两条路径结论逐字段一致。
     */
    private fun fit(
        sourceWidth: Int,
        sourceHeight: Int,
        targetRatio: Double,
        mode: CoverFocusMode?,
        focusOffset: Double,
        modeToken: String?,
    ): CoverFocusState {
        if (sourceWidth <= 0) {
            return reject(
                CoverFocusRejectReason.SOURCE_WIDTH_NOT_POSITIVE,
                "原图宽 ≤ 0：$sourceWidth；不按零宽落窗。",
            )
        }
        if (sourceHeight <= 0) {
            return reject(
                CoverFocusRejectReason.SOURCE_HEIGHT_NOT_POSITIVE,
                "原图高 ≤ 0：$sourceHeight；不按零高落窗。",
            )
        }

        val resolvedMode = mode ?: CoverFocusMode.fromToken(modeToken) ?: return reject(
            CoverFocusRejectReason.UNKNOWN_FOCUS_MODE,
            "焦点模式标识「$modeToken」无法识别；不静默按居中处理。",
        )

        if (targetRatio <= 0) {
            return reject(
                CoverFocusRejectReason.TARGET_RATIO_NOT_POSITIVE,
                "目标宽高比 ≤ 0：$targetRatio；比例几何不可为非正，不兜底成 1:1。",
            )
        }
        if (focusOffset < CoverFocusLimits.OFFSET_MIN) {
            return reject(
                CoverFocusRejectReason.FOCUS_OFFSET_NEGATIVE,
                "偏移份额为负：$focusOffset；份额几何不可为负，不兜底成 0。",
            )
        }
        if (focusOffset > CoverFocusLimits.OFFSET_MAX) {
            return reject(
                CoverFocusRejectReason.FOCUS_OFFSET_OUT_OF_RANGE,
                "偏移份额 $focusOffset 越出可裁区间 " +
                    "[${CoverFocusLimits.OFFSET_MIN}, ${CoverFocusLimits.OFFSET_MAX}]；" +
                    "越界拒绝而非静默夹到边界值。",
            )
        }

        val sourceRatio = sourceWidth.toDouble() / sourceHeight.toDouble()
        val extremeSource = sourceRatio >= CoverFocusLimits.EXTREME_RATIO ||
            sourceRatio <= 1.0 / CoverFocusLimits.EXTREME_RATIO
        val extremeTarget = targetRatio >= CoverFocusLimits.EXTREME_RATIO ||
            targetRatio <= 1.0 / CoverFocusLimits.EXTREME_RATIO
        if (extremeSource || extremeTarget) {
            return reject(
                CoverFocusRejectReason.EXTREME_RATIO,
                "极端宽高比：源比 $sourceRatio，目标比 $targetRatio；阈值 " +
                    "${CoverFocusLimits.EXTREME_RATIO}:1，极端比下焦点窗几何失真。",
            )
        }

        val fraction = fractionOf(resolvedMode, focusOffset)
        return layoutWindow(
            sourceWidth = sourceWidth,
            sourceHeight = sourceHeight,
            targetRatio = targetRatio,
            mode = resolvedMode,
            fraction = fraction,
        )
    }

    /**
     * 模式 → 生效份额：居中 0.5、顶 / 左 0.0、底 / 右 1.0、自定义取入参份额。
     */
    private fun fractionOf(mode: CoverFocusMode, focusOffset: Double): Double = when (mode) {
        CoverFocusMode.CENTER -> 0.5
        CoverFocusMode.TOP -> CoverFocusLimits.OFFSET_MIN
        CoverFocusMode.BOTTOM -> CoverFocusLimits.OFFSET_MAX
        CoverFocusMode.CUSTOM -> focusOffset
    }

    /**
     * 落窗几何：按目标比在多出的方向裁窗，份额乘余量得起点；余量为 0（两比相等）整图不裁。
     * 起点防御性夹进 [0, 余量]，夹取方向回报 [CoverFocusClampDirection]；份额本身越界已在上游拒绝。
     *
     * 像素余量按四舍五入取整（与 [ShelfCoverCropper] 同一取整口径），奇数余量落点确定，禁浮点直出。
     */
    private fun layoutWindow(
        sourceWidth: Int,
        sourceHeight: Int,
        targetRatio: Double,
        mode: CoverFocusMode,
        fraction: Double,
    ): CoverFocusState {
        val sourceRatio = sourceWidth.toDouble() / sourceHeight.toDouble()

        val axis: CoverFocusAxis
        val cropLength: Int
        val fullLength: Int
        val margin: Int

        when {
            sourceRatio > targetRatio -> {
                // 源更宽：裁左右，纵向保留全高。
                axis = CoverFocusAxis.HORIZONTAL_CROP
                cropLength = Math.round(sourceHeight * targetRatio).toInt()
                    .coerceAtMost(sourceWidth)
                fullLength = sourceWidth
                margin = fullLength - cropLength
            }

            sourceRatio < targetRatio -> {
                // 源更高：裁上下，横向保留全宽。
                axis = CoverFocusAxis.VERTICAL_CROP
                cropLength = Math.round(sourceWidth / targetRatio).toInt()
                    .coerceAtMost(sourceHeight)
                fullLength = sourceHeight
                margin = fullLength - cropLength
            }

            // 两比相等：整图即目标比，不裁。
            else -> {
                axis = CoverFocusAxis.NO_CROP
                cropLength = sourceWidth
                fullLength = sourceWidth
                margin = 0
            }
        }

        val rawStart = Math.round(margin * fraction).toInt()
        val clampDirection = when {
            rawStart < 0 -> CoverFocusClampDirection.TO_START
            rawStart > margin -> CoverFocusClampDirection.TO_END
            else -> CoverFocusClampDirection.NONE
        }
        val cropStart = rawStart.coerceIn(0, margin)

        return CoverFocusState.Focused(
            sourceWidth = sourceWidth,
            sourceHeight = sourceHeight,
            targetRatio = targetRatio,
            mode = mode,
            axis = axis,
            offsetFraction = fraction,
            cropStart = cropStart,
            cropLength = cropLength,
            fullLength = fullLength,
            clampDirection = clampDirection,
        )
    }

    /** 拼拒绝态；抽出避免各分支重复构造细节串。 */
    private fun reject(reason: CoverFocusRejectReason, detail: String): CoverFocusState =
        CoverFocusState.Rejected(reason = reason, detail = detail)
}
