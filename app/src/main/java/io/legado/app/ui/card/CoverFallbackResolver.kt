package io.legado.app.ui.card

import kotlin.math.roundToInt

/**
 * 封面占位与降级纯判定器：给定阶段、卡型、书名作者、封面引用与位图宽高，
 * 输出 [CoverFallbackState] 封闭结论；不读时钟 / 随机 / 网络，不碰平台位图句柄。
 *
 * 职责边界（W22）：本件只做卡面槽位级状态裁决、稳定取色键与展示裁剪框；
 * 占位字取舍 / 前景底色配对归 `core/cover/CoverPlaceholderPlanner`，
 * 解码后裁剪矩形 / 目标像素 / 压缩编码归 `core/thumb/CoverThumbPlanner`，接线层汇合。
 */
object CoverFallbackResolver {

    /** 封面位图长边像素上限（兜底）：规格未单列封面位图像素红线；书架卡显示面小（切片-25:20 屏宽×0.28），按 2x 余量取长边 1024px，超出不进内存解码。 */
    const val MAX_COVER_EDGE_PX: Int = 1024

    /** FNV-1a 32 位初始偏移基线（FNV 规范常数；改动即历史配色全部漂移，禁调）。 */
    private const val FNV_OFFSET_BASIS: Long = 2166136261L

    /** FNV-1a 32 位质数（FNV 规范常数；改动即配色口径漂移，禁调）。 */
    private const val FNV_PRIME: Long = 16777619L

    /** 32 位回绕掩码：散列只保留低 32 位，跨运行时口径一致。 */
    private const val FNV_MASK: Long = 0xFFFFFFFFL

    /** 缺图降级候选色板：只取 P1 规格五色；浅底面键排在末位，避免大面积近白块先命中。 */
    private val FALLBACK_PALETTE: List<CoverPaletteKey> = listOf(
        CoverPaletteKey.INK,
        CoverPaletteKey.STONE_BLUE,
        CoverPaletteKey.BRAND_GOLD,
        CoverPaletteKey.BG_SURFACE,
        CoverPaletteKey.PAPER_WHITE,
    )

    /**
     * 对一份封面输入做封闭判定。
     * 校验顺序：阶段闸 → 卡型闸 → 相位分流（失败 / 缺图 / 已解码）；非法维度落 sealed 分支，禁 `null` 兜底。
     *
     * @param input 封面判定输入（纯数据）。
     * @return 六态互斥结论之一。
     */
    fun resolve(input: CoverInput): CoverFallbackState {
        when (input.phase) {
            CoverPhase.UNLOADED -> return CoverFallbackState.Unloaded
            CoverPhase.LOADING -> return CoverFallbackState.Loading
            else -> Unit
        }
        val tier = tierForKind(input.kindKey) ?: return CoverFallbackState.Failed(
            code = CoverFailureCode.UnknownKind,
            reason = "卡型「${input.kindKey}」未命中 12 类规格；须上层回传合法类型键名，不兜底成默认档",
        )
        return when (input.phase) {
            CoverPhase.FAILED -> CoverFallbackState.Failed(
                code = CoverFailureCode.DecodeFailure,
                reason = "封面资源加载 / 解码失败；保留失败原因码，由上层决定重试或降级",
            )
            CoverPhase.MISSING -> resolveMissing(input, tier)
            CoverPhase.DECODED -> resolveDecoded(input, tier)
            CoverPhase.UNLOADED, CoverPhase.LOADING -> CoverFallbackState.Unloaded
        }
    }

    /** 按 12 类规格键名取长宽比档；未命中返回 `null`，由判定方落未知卡型态，不兜底成默认档。 */
    fun tierForKind(kindKey: String): CoverAspectTier? {
        val binding = CardKindTokens.fromSpecKey(kindKey) ?: return null
        return when (binding.kind) {
            CardKind.BOOK, CardKind.CLASSIC -> CoverAspectTier.PORTRAIT_2_3
            CardKind.BATTLE, CardKind.TOPIC, CardKind.SEARCH_RESULT,
                CardKind.OBJECT_INDEX, CardKind.OBJECT_ENTRY, CardKind.SETTING_ROW,
                CardKind.RELATION_NODE -> CoverAspectTier.LANDSCAPE_4_3
            CardKind.MARX_PARTY, CardKind.SHARE, CardKind.EMPTY_STATE -> CoverAspectTier.SQUARE_1_1
        }
    }

    /** 按书名（优先）或作者稳定取规格色板键；同一书名恒定同色，同输入幂等。 */
    fun paletteKeyFor(title: String, author: String): CoverPaletteKey {
        val seed = stableSeed(title, author)
        if (seed.isEmpty()) return FALLBACK_PALETTE.first()
        val hash = fnv1a(seed)
        val rawIndex = (hash % FALLBACK_PALETTE.size).toInt()
        val index = if (rawIndex < 0) rawIndex + FALLBACK_PALETTE.size else rawIndex
        return FALLBACK_PALETTE[index]
    }

    /**
     * 居中等比裁剪：源图宽高比与目标档不一致时，只裁去多余边，不拉伸、不补边。
     * 源图非法（边 ≤ 0）返回零尺寸裁剪框，不抛异常。
     */
    fun centerCrop(sourceWidth: Int, sourceHeight: Int, tier: CoverAspectTier): CoverCrop {
        if (sourceWidth <= 0 || sourceHeight <= 0) {
            return CoverCrop(sourceWidth, sourceHeight, 0, 0, 0, 0, tier)
        }
        val targetRatio = tier.ratio
        val sourceRatio = sourceWidth.toFloat() / sourceHeight.toFloat()
        var cropWidth = sourceWidth
        var cropHeight = sourceHeight
        if (sourceRatio > targetRatio) {
            // 源图偏宽：保高，裁左右两侧。
            cropWidth = (sourceHeight * targetRatio).roundToInt().coerceAtMost(sourceWidth)
            cropHeight = sourceHeight
        } else if (sourceRatio < targetRatio) {
            // 源图偏高：保宽，裁上下两端。
            cropHeight = (sourceWidth / targetRatio).roundToInt().coerceAtMost(sourceHeight)
            cropWidth = sourceWidth
        }
        val cropX = ((sourceWidth - cropWidth) / 2).coerceAtLeast(0)
        val cropY = ((sourceHeight - cropHeight) / 2).coerceAtLeast(0)
        return CoverCrop(sourceWidth, sourceHeight, cropX, cropY, cropWidth, cropHeight, tier)
    }

    /** 尺寸闸：宽高均为正且不超长边上限才放行；贴边等于上限不拒。 */
    fun withinSizeLimit(width: Int, height: Int): Boolean =
        width in 1..MAX_COVER_EDGE_PX && height in 1..MAX_COVER_EDGE_PX

    /** 取稳定种子：书名折叠后非空取书名，否则取作者；两者皆空返回空串，由上层落空书名态。 */
    internal fun stableSeed(title: String, author: String): String {
        val trimmedTitle = title.trim()
        if (trimmedTitle.isNotEmpty()) return trimmedTitle
        return author.trim()
    }

    // ---- 内部实现 ----

    /** 缺图路径：种子为空落空书名失败态；否则给稳定色块键，禁止回退到空白。 */
    private fun resolveMissing(input: CoverInput, tier: CoverAspectTier): CoverFallbackState {
        val seed = stableSeed(input.title, input.author)
        if (seed.isEmpty()) {
            return CoverFallbackState.Failed(
                code = CoverFailureCode.EmptyTitle,
                reason = "缺图兜底但书名与作者均为空；须上层先回传书名后再生成色块",
            )
        }
        return CoverFallbackState.FallbackBlock(
            paletteKey = paletteKeyFor(input.title, input.author),
            seed = seed,
            tier = tier,
        )
    }

    /** 已解码路径：零尺寸闸 → 超尺寸闸 → 空引用回退缺图 → 等比裁剪出已显示态。 */
    private fun resolveDecoded(input: CoverInput, tier: CoverAspectTier): CoverFallbackState {
        if (input.pixelWidth <= 0 || input.pixelHeight <= 0) {
            return CoverFallbackState.Failed(
                code = CoverFailureCode.ZeroDimension,
                reason = "封面尺寸 ${input.pixelWidth}×${input.pixelHeight} 含非正边；位图非法，不进入裁剪",
            )
        }
        if (!withinSizeLimit(input.pixelWidth, input.pixelHeight)) {
            return CoverFallbackState.RejectedTooLarge(
                pixelWidth = input.pixelWidth,
                pixelHeight = input.pixelHeight,
                maxWidthPx = MAX_COVER_EDGE_PX,
                maxHeightPx = MAX_COVER_EDGE_PX,
            )
        }
        val ref = input.imageRef?.trim().orEmpty()
        if (ref.isEmpty()) {
            // 已解码相位但引用为空：按缺图路径走，不静默出空白块。
            return resolveMissing(input, tier)
        }
        val crop = centerCrop(input.pixelWidth, input.pixelHeight, tier)
        return CoverFallbackState.Shown(
            imageRef = ref,
            sourceWidth = input.pixelWidth,
            sourceHeight = input.pixelHeight,
            crop = crop,
        )
    }

    /** FNV-1a 32 位稳定散列：不用 String.hashCode（按 UTF-16 求和、分布偏弱）；同输入跨运行恒定。 */
    private fun fnv1a(text: String): Long {
        var hash = FNV_OFFSET_BASIS
        for (ch in text) {
            hash = (hash xor ch.code.toLong()) * FNV_PRIME and FNV_MASK
        }
        return hash
    }
}
