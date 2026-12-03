package io.legado.app.core.ink

/**
 * 笔色与线宽档位选择纯函数裁决器（core 侧纯 JVM：只做档表定位、色键与线宽校验、
 * 下限显式夹取，不引 Android / ui 类型，不抛检查异常，所有边界进 [InkBrushState] sealed 分支）。
 *
 * 〔口径〕入口 [select]：档表空闸 → 档序号定位闸 → 色键非空闸 → 线宽有限 / 正宽 / 区间闸。
 * 同一档序号 + 同一线宽 + 同一档表逐次复现同一结论；选择器不持有可变成员、不读系统时钟；
 * 档位按序号在列表内线性定位，结果不依赖 hash 序，档表输入序即档位归属序。
 *
 * 〔校验顺序〕档表为空 → 档未知 → 色键为空 → 线宽非有限 → 线宽非正 → 超上限 → 低于下限夹取。
 * 非法输入原值随拒绝态回显，不静默夹取上限、不就近替选、不裸抛、不留空白态；低于下限只夹到
 * 下限并回带原值，超上限一律拒绝。
 */
object InkBrushSelector {

    /**
     * 按事件裁决档位结论；选档与切档共用同一口径，事件类型不改变分支判定。
     *
     * @param event 选档 / 切档事件，携带目标档序号与可选覆盖线宽。
     * @param table 档位封闭集；默认 [InkBrushDefaults.DEFAULT_TABLE]。
     * @return 三分支之一：[InkBrushState.Selected] 区间内选中、[InkBrushState.Clamped]
     *         低于下限显式夹取、[InkBrushState.Rejected] 准入非法并带原因码。
     */
    fun select(
        event: InkBrushEvent,
        table: List<InkBrushTier> = InkBrushDefaults.DEFAULT_TABLE,
    ): InkBrushState {
        val tierIndex = when (event) {
            is InkBrushEvent.Select -> event.tierIndex
            is InkBrushEvent.SwitchTier -> event.tierIndex
        }
        val requestedWidth = when (event) {
            is InkBrushEvent.Select -> event.requestedWidth
            is InkBrushEvent.SwitchTier -> event.requestedWidth
        }
        return resolve(tierIndex, requestedWidth, table)
    }

    /**
     * 选档便捷入口：按档序号定位档位，可覆盖默认线宽。
     *
     * @param tierIndex 目标档序号；须落在档表封闭集内。
     * @param requestedWidth 覆盖线宽；`null` 取档位默认线宽。
     * @param table 档位封闭集；默认 [InkBrushDefaults.DEFAULT_TABLE]。
     * @return 同 [select] 的三分支结论。
     */
    fun select(
        tierIndex: Int,
        requestedWidth: Double? = null,
        table: List<InkBrushTier> = InkBrushDefaults.DEFAULT_TABLE,
    ): InkBrushState = resolve(tierIndex, requestedWidth, table)

    // ---- 内部工具 ----

    /**
     * 裁决主体：校验顺序固定，便于上层按原因码分流；每闸未过即落对应拒绝分支。
     */
    private fun resolve(
        tierIndex: Int,
        requestedWidth: Double?,
        table: List<InkBrushTier>,
    ): InkBrushState {
        // 档表空闸：封闭集无条目，拒绝而非默认落第一档。
        if (table.isEmpty()) {
            return InkBrushState.Rejected(
                reason = BrushFailureReason.EMPTY_TABLE,
                detail = "档表为空：无档可选，请求序号=$tierIndex",
                requestedIndex = tierIndex,
            )
        }

        // 档定位闸：序号须在表内；未命中不就近替选，回显请求序号。
        val tier = table.firstOrNull { it.index == tierIndex }
            ?: return InkBrushState.Rejected(
                reason = BrushFailureReason.UNKNOWN_TIER,
                detail = "档未知：index=$tierIndex 不在档表封闭集内（表内序号 ${table.map { it.index }}）",
                requestedIndex = tierIndex,
            )

        // 色键闸：空串 / 纯空白拒绝；内核不解析色值，但空色键无法绑定着色层。
        if (tier.colorKey.isBlank()) {
            return InkBrushState.Rejected(
                reason = BrushFailureReason.EMPTY_COLOR_KEY,
                detail = "色键为空：index=${tier.index} 的 colorKey 为空白，无法绑定着色",
                requestedIndex = tierIndex,
            )
        }

        // 生效候选宽：调用方覆盖优先，否则取档位默认线宽。
        val width = requestedWidth ?: tier.width

        // 非有限闸：NaN / ±Infinity 拒收，宽度链无法在其上保持确定性。
        if (!width.isFinite()) {
            return InkBrushState.Rejected(
                reason = BrushFailureReason.NON_FINITE_INPUT,
                detail = "线宽非有限：width=$width（档 index=${tier.index}）",
                requestedIndex = tierIndex,
            )
        }

        // 正宽闸：零宽出墨不可见，负宽无几何意义。
        if (width <= 0.0) {
            return InkBrushState.Rejected(
                reason = BrushFailureReason.WIDTH_NON_POSITIVE,
                detail = "线宽非正：width=$width（档 index=${tier.index}）",
                requestedIndex = tierIndex,
            )
        }

        // 超上限闸：上限之上不出墨，拒绝而非静默夹到上限。
        if (width > InkBrushDefaults.MAX_WIDTH) {
            return InkBrushState.Rejected(
                reason = BrushFailureReason.WIDTH_ABOVE_MAX,
                detail = "线宽超上限：width=$width > ${InkBrushDefaults.MAX_WIDTH}（档 index=${tier.index}）",
                requestedIndex = tierIndex,
            )
        }

        // 下限夹取：低于下限显式夹到下限并回带原值，夹取留痕可复核。
        if (width < InkBrushDefaults.MIN_WIDTH) {
            return InkBrushState.Clamped(
                tier = tier,
                originalWidth = width,
                effectiveWidth = InkBrushDefaults.MIN_WIDTH,
            )
        }

        // 区间内（含等于上下限）：选中档位与生效线宽。
        return InkBrushState.Selected(tier = tier, width = width)
    }
}
