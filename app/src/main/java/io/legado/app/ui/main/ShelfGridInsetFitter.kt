package io.legado.app.ui.main

/**
 * 书架网格间距与安全区适配归约器（纯函数，普通 JVM 单测可直接驱动）。
 *
 * 规则口径（沿 [ShelfGridInsetState] 状态件分工边界）：
 *  - 安全区求交：单侧边距 = max(基础边距, 该侧安全区内边距)，基础边距盖不住安全区
 *    时由安全区抬升边距，两侧分别求交；
 *  - 超界收缩：双侧边距合计超出「屏宽 − 两侧安全区 − 列间间距总量」的余量时，按
 *    原双侧边距比例收缩到余量内；余量为负说明零边距仍放不下，落
 *    [ShelfGridInsetState.Rejected] 原因 [ShelfGridInsetRejectReason.SHRUNK_MARGIN_NEGATIVE]；
 *  - 列间距 = 基础间距；行间距兜底沿用基础间距（规格未给独立行距档）；
 *  - 内容可用宽 = 屏宽 − 双侧实际边距；
 *  - 拒绝：屏宽非正、列数 0 或超上限、安全区内边距大于屏宽、基础间距非正、收缩后
 *    边距为负、尺寸类与列数不匹配，另含内边距 / 基础边距非负闸，各落封闭拒绝
 *    分支，不抛裸异常、不返回 null、不静默兜底默认边距；
 *  - 幂等确定：同输入两次适配逐字段一致；纯算术，不读全局状态、不保留跨次可变状态，
 *    不依赖集合遍历序与 hash 序。
 *
 * 纯函数：无 Android、无协程、无 IO，不碰平台 / 网络 / Compose，不取系统时钟。
 */
object ShelfGridInsetFitter {

    /**
     * 适配一次网格间距请求 → 结论快照；校验失败落 [ShelfGridInsetState.Rejected]，
     * 接受路径落 [ShelfGridInsetState.Fitted]。
     *
     * @param request 间距适配输入快照
     * @return 两族 sealed 结论之一；非法输入不带默认边距 / 默认列数兜底
     */
    fun fit(request: ShelfGridInsetRequest): ShelfGridInsetState {
        validate(request)?.let { return it }

        val rawLeft = maxOf(request.baseMargin, request.insets.left)
        val rawRight = maxOf(request.baseMargin, request.insets.right)
        val gapTotal = (request.columns - 1) * request.baseSpacing
        val marginBudget =
            request.screenWidth - request.insets.left - request.insets.right - gapTotal

        if (marginBudget < 0.0) {
            return reject(
                reason = ShelfGridInsetRejectReason.SHRUNK_MARGIN_NEGATIVE,
                detail = "收缩后边距为负：屏宽 ${request.screenWidth} 扣安全区 " +
                    "(${request.insets.left} + ${request.insets.right}) 与列间间距总量 " +
                    "$gapTotal 后余量 $marginBudget < 0，零边距仍放不下，交调用方减列或减间距。",
                request = request,
            )
        }

        val rawSideTotal = rawLeft + rawRight
        val finalLeft: Double
        val finalRight: Double
        if (rawSideTotal <= marginBudget || rawSideTotal == 0.0) {
            finalLeft = rawLeft
            finalRight = rawRight
        } else {
            finalLeft = marginBudget * (rawLeft / rawSideTotal)
            finalRight = marginBudget - finalLeft
        }

        val contentWidth = request.screenWidth - finalLeft - finalRight
        return ShelfGridInsetState.Fitted(
            leftMargin = finalLeft,
            rightMargin = finalRight,
            columnGap = request.baseSpacing,
            rowGap = request.baseSpacing,
            contentWidth = contentWidth,
            columns = request.columns,
            sizeClass = request.sizeClass,
            request = request,
        )
    }

    /**
     * 事件归约入口：把一串适配事件依次喂给 [fit]；空序列返回 null，上游初始态口径
     * 由宿主决定，本件只做纯映射，不持有状态。
     *
     * @param events 事件序列；顺序固定按入参排列，不依赖 hash 序
     * @return 最后一条事件对应的结论；空序列返回 null
     */
    fun fitAll(events: List<ShelfGridInsetEvent>): ShelfGridInsetState? {
        var current: ShelfGridInsetState? = null
        for (event in events) {
            current = when (event) {
                is ShelfGridInsetEvent.Fit -> fit(event.request)
            }
        }
        return current
    }

    /**
     * 输入校验：按「屏宽 → 列数 → 内边距非负 → 基础边距非负 → 间距非正 → 安全区超宽
     * → 档位匹配」固定顺序闸；合法返回 null。校验顺序写死以保证拒绝原因确定可复现，
     * 不随调用面漂移。
     */
    private fun validate(request: ShelfGridInsetRequest): ShelfGridInsetState.Rejected? = when {
        request.screenWidth <= 0.0 -> reject(
            reason = ShelfGridInsetRejectReason.SCREEN_WIDTH_NOT_POSITIVE,
            detail = "屏宽 ${request.screenWidth} ≤ 0：宽度测量值非法，不按零宽推算边距。",
            request = request,
        )

        request.columns <= 0 || request.columns > ShelfGridInsetThresholds.MAX_COLUMNS ->
            reject(
                reason = ShelfGridInsetRejectReason.COLUMN_COUNT_INVALID,
                detail = "列数 ${request.columns} 非法：须 ∈ " +
                    "[1, ${ShelfGridInsetThresholds.MAX_COLUMNS}]，交调用方修正列数。",
                request = request,
            )

        request.insets.left < 0.0 || request.insets.right < 0.0 ||
            request.insets.top < 0.0 || request.insets.bottom < 0.0 -> reject(
                reason = ShelfGridInsetRejectReason.NEGATIVE_SAFE_AREA_INSET,
                detail = "安全区内边距含负值：left=${request.insets.left}, " +
                    "right=${request.insets.right}, top=${request.insets.top}, " +
                    "bottom=${request.insets.bottom}；测量值不可为负。",
                request = request,
            )

        request.baseMargin < 0.0 -> reject(
            reason = ShelfGridInsetRejectReason.NEGATIVE_BASE_MARGIN,
            detail = "基础边距 ${request.baseMargin} 为负：边距不可为负。",
            request = request,
        )

        request.baseSpacing <= 0.0 -> reject(
            reason = ShelfGridInsetRejectReason.BASE_SPACING_NOT_POSITIVE,
            detail = "基础间距 ${request.baseSpacing} ≤ 0：卡片间距不可为零或为负。",
            request = request,
        )

        request.insets.left + request.insets.right > request.screenWidth -> reject(
            reason = ShelfGridInsetRejectReason.SAFE_AREA_INSET_TOO_LARGE,
            detail = "安全区左右合计 ${request.insets.left + request.insets.right} " +
                "> 屏宽 ${request.screenWidth}：安全区已占满整屏，网格无横向落点。",
            request = request,
        )

        request.columns !in request.sizeClass.columnRange -> reject(
            reason = ShelfGridInsetRejectReason.SIZE_CLASS_COLUMN_MISMATCH,
            detail = "列数 ${request.columns} 不在 ${request.sizeClass} 档位区间 " +
                "${request.sizeClass.columnRange}：尺寸类与列数不匹配。",
            request = request,
        )

        else -> null
    }

    /** 组装拒绝结论；明细与输入原样保留，便于追溯是哪一处入参触发非法分支。 */
    private fun reject(
        reason: ShelfGridInsetRejectReason,
        detail: String,
        request: ShelfGridInsetRequest,
    ): ShelfGridInsetState.Rejected = ShelfGridInsetState.Rejected(
        reason = reason,
        detail = detail,
        request = request,
    )
}
