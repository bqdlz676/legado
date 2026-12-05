package io.legado.app.core.thumb

/**
 * 封面裁剪与压缩决策内核（纯 JVM，零平台依赖）。
 *
 * 为什么存在：书架格 / 详情页大图 / 分享卡三处展示槽对封面的宽高比、像素密度、
 * 编码格式与质量档要求各不相同；原图是否需要重压、裁哪一块、压到多大、预估占多少
 * 字节，是一套不依赖平台位图解码 / 绘制句柄 / UI 的规则。沉到 core 可被
 * 纯 JVM 单测，接线层只按结论调解码与编码端口。本件只算决策：不解码图片、不读
 * 系统屏幕参数、不读时钟，同输入两次决策一致（纯度闸 `data_scripts/check-core-purity.py`
 * 机械判红）。
 *
 * 〔口径冻结〕
 * - 三处目标比、基准短边、密度倍率、质量等级、每像素字节系数、偏置上限、复用阈值、
 *   比例过差阈值全部集中在本文件枚举与常量处，不在裁剪 / 估算分支里散落魔法数。
 * - 边界全部 sealed：原图非法 / 目标非法 / 密度档非法 / 格式非法 / 比例过差各有封闭
 *   分支，禁 null、禁静默降级、禁空白态；比例过差仍给出裁剪矩形与完整决策并打标。
 * - 复用判定：预估字节 ≤ 原字节 × [REUSE_RATIO] 且目标像素不超原图 → 复用原图；
 *   否则重压并带回原因。
 *
 * 〔规格回源〕`docs/落文-规格切片/切片-10-书架页.md` 只描述书架卡片悬浮墨色与
 * 「无封面图，书名就是封面」的视觉口径，未给封面缩略图的裁剪比 / 像素 / 压缩参数；
 * `docs/落文-规格切片/切片-08-性能红线.md` 第 32 行的「视锥体外裁剪」指 3D 地形
 * 格剔除，与封面裁剪无关。故三处宽高比、基准短边、密度倍率、质量档与字节系数均按
 * 常见书封展示口径自主兜底，待 B 段对齐设计令牌。
 */
object CoverThumbPlanner {

    /**
     * 三处展示槽位；目标宽高比与基准短边集中在此定义，新增槽位只扩枚举不改分支。
     *
     * 基准短边为设计像素，密度倍率作用于它；规格未给具体像素，数值按槽位展示体量
     * 兜底（书架格最小、详情页最大、分享卡居中）。
     */
    enum class DisplaySlot(
        /** 目标宽（宽高比分子）。 */
        val ratioWidth: Int,
        /** 目标高（宽高比分母）。 */
        val ratioHeight: Int,
        /** 基准短边（设计像素；密度倍率乘此值，再被原图短边封顶）。 */
        val baseShortEdge: Int,
    ) {
        /** 书架格：竖版书封 3:4，基准短边 120px。 */
        SHELF_GRID(3, 4, 120),

        /** 详情页大图：近竖版 4:5，基准短边 320px。 */
        DETAIL_HERO(4, 5, 320),

        /** 分享卡：方形 1:1，基准短边 240px。 */
        SHARE_CARD(1, 1, 240);
    }

    /**
     * 设备密度档；短边倍率 1x / 1.5x / 2x 集中定义。
     *
     * 未知标签走 [ThumbPlan.InvalidDensity]，不兜底成中档，防止低密设备被压出 2x 体积。
     */
    enum class DensityTier(val label: String, val scale: Double) {
        /** 低密度：1x，短边不放大。 */
        LOW("low", 1.0),

        /** 中密度：1.5x。 */
        MEDIUM("medium", 1.5),

        /** 高密度：2x，供高分屏细节；仍被原图短边封顶。 */
        HIGH("high", 2.0);

        companion object {
            /** 按标签反查档位；查不到返回 null，由决策层判 [ThumbPlan.InvalidDensity]。 */
            fun fromLabel(label: String): DensityTier? =
                entries.firstOrNull { it.label == label }
        }
    }

    /**
     * 质量档：0–100 三档；等级值与体积优先序集中定义。
     *
     * SMALLER 体积优先（60）< BALANCED 均衡（80）< CLEAR 清晰优先（95）；
     * 预估字节随等级单调递增，供上层按场景选档。
     */
    enum class QualityTier(val qualityLevel: Int) {
        /** 体积优先：压缩到 60，书架格等小图优先省体积。 */
        SMALLER(60),

        /** 均衡：80，默认档兼顾体积与清晰度。 */
        BALANCED(80),

        /** 清晰优先：95，详情页大图优先保细节。 */
        CLEAR(95);
    }

    /**
     * 目标编码格式；每像素基准字节系数（质量 100 时）集中定义。
     *
     * 系数为压缩后平均估计值：PNG 无损偏高、JPEG 中等、WEBP 最省；格式未知走
     * [ThumbPlan.InvalidFormat]，不兜底成 JPEG。
     */
    enum class ImageFormat(val label: String, val bytesPerPixelAtMaxQuality: Double) {
        /** JPEG：有损，基准 0.20 字节 / 像素。 */
        JPEG("jpeg", 0.20),

        /** PNG：无损，基准 1.50 字节 / 像素。 */
        PNG("png", 1.50),

        /** WEBP：有损 / 透明，基准 0.12 字节 / 像素。 */
        WEBP("webp", 0.12);

        companion object {
            /** 按标签反查格式；查不到返回 null，由决策层判 [ThumbPlan.InvalidFormat]。 */
            fun fromLabel(label: String): ImageFormat? =
                entries.firstOrNull { it.label == label }
        }
    }

    /** 关键区偏置上限：纵向可在可裁余量内偏移的最大比例（0.15 = 余量的 15%）。 */
    const val BIAS_MAX_FRACTION: Double = 0.15

    /** 复用原图阈值：预估字节 ≤ 原字节 × 此比值且尺寸达标即不复压。 */
    const val REUSE_RATIO: Double = 1.10

    /** 比例过差阈值：原图比与目标比之商（大者除小者）超过此值判 [ThumbPlan.PoorAspect]。 */
    const val ASPECT_POOR_RATIO: Double = 3.0

    /**
     * 裁剪矩形（像素，左闭右开）；[biasApplied] 记录本次纵向偏置落在哪一档（-1..1），
     * 居中裁为 0，供上层回源核对偏置是否生效。
     */
    data class CropRect(
        /** 左边界（含）。 */
        val left: Int,
        /** 上边界（含）。 */
        val top: Int,
        /** 右边界（不含）。 */
        val right: Int,
        /** 下边界（不含）。 */
        val bottom: Int,
        /** 本次纵向偏置档位：+1 偏上、-1 偏下、0 居中。 */
        val biasApplied: Double,
    )

    /**
     * 决策结果封闭族：成立 / 比例过差之外，各边界态各带失败上下文，禁 null 兜底、
     * 禁静默降级、禁空白态。
     */
    sealed interface ThumbPlan {

        /** 决策成立：含裁剪矩形、目标像素、质量档、预估字节与是否复用原图。 */
        data class Decided(
            /** 命中的展示槽位。 */
            val slot: DisplaySlot,
            /** 居中裁 + 关键区偏置后的裁剪矩形。 */
            val crop: CropRect,
            /** 目标宽（像素，已被原图短边封顶）。 */
            val targetWidth: Int,
            /** 目标高（像素，已被原图长边封顶）。 */
            val targetHeight: Int,
            /** 所选质量档。 */
            val quality: QualityTier,
            /** 质量等级 0–100。 */
            val qualityLevel: Int,
            /** 所选编码格式。 */
            val format: ImageFormat,
            /** 预估字节（目标像素 × 格式系数 × 质量占比）。 */
            val estimatedBytes: Long,
            /** true = 复用原图；false = 需重压。 */
            val reuseOriginal: Boolean,
            /** 决策原因（复用 / 重压各自带一句可回源说明）。 */
            val reason: String,
        ) : ThumbPlan

        /** 比例过差态：仍给出完整 [Decided] 与裁剪矩形，只打标供上层提示裁剪损失。 */
        data class PoorAspect(
            /** 过差情形下仍成立的决策。 */
            val decision: Decided,
            /** 原图宽高比。 */
            val sourceRatio: Double,
            /** 目标宽高比。 */
            val targetRatio: Double,
            /** 过差原因（两比值与阈值）。 */
            val reason: String,
        ) : ThumbPlan

        /** 原图非法态：宽或高 ≤0；不静默按零尺寸裁剪。 */
        data class InvalidSource(
            /** 原图宽（非法值原样回传）。 */
            val sourceWidth: Int,
            /** 原图高（非法值原样回传）。 */
            val sourceHeight: Int,
            /** 非法原因。 */
            val reason: String,
        ) : ThumbPlan

        /** 目标非法态：展示短边 ≤0；不静默取槽位基准短边兜底。 */
        data class InvalidTarget(
            /** 传入的展示短边（非法值原样回传）。 */
            val displayShortEdge: Int,
            /** 非法原因。 */
            val reason: String,
        ) : ThumbPlan

        /** 密度档非法态：标签不在三档表内；不兜底成中档。 */
        data class InvalidDensity(
            /** 原始标签（原样回传留痕）。 */
            val rawLabel: String,
            /** 非法原因。 */
            val reason: String,
        ) : ThumbPlan

        /** 格式非法态：标签不在格式表内；不兜底成 JPEG。 */
        data class InvalidFormat(
            /** 原始标签（原样回传留痕）。 */
            val rawLabel: String,
            /** 非法原因。 */
            val reason: String,
        ) : ThumbPlan
    }

    /**
     * 算一路封面缩略决策。纯函数：同输入两次结果一致；不解码图片、不读平台状态。
     *
     * 校验顺序固定为：原图非法 → 目标非法 → 密度档非法 → 格式非法 → 比例过差判定 →
     * 裁剪矩形 → 目标像素 → 预估字节 → 复用 / 重压。顺序写死是为了同输入两次决策走
     * 同一分支，保证确定性。
     *
     * @param sourceWidth 原图宽（像素），≤0 走 [ThumbPlan.InvalidSource]
     * @param sourceHeight 原图高（像素），≤0 走 [ThumbPlan.InvalidSource]
     * @param sourceBytes 原图实际字节数；用于复用阈值比较
     * @param slot 展示槽位（书架格 / 详情页 / 分享卡）
     * @param densityLabel 密度档标签（low / medium / high），未知走 [ThumbPlan.InvalidDensity]
     * @param formatLabel 格式标签（jpeg / png / webp），未知走 [ThumbPlan.InvalidFormat]
     * @param quality 质量档（体积优先 / 均衡 / 清晰优先）
     * @param biasY 关键区纵向偏置，-1..1：+1 偏上、-1 偏下、0 居中；越界按端点夹紧
     * @param displayShortEdge 调用方实测展示短边（像素）；0 表示取槽位基准短边，≤0 走
     *   [ThumbPlan.InvalidTarget]
     */
    fun plan(
        sourceWidth: Int,
        sourceHeight: Int,
        sourceBytes: Long,
        slot: DisplaySlot,
        densityLabel: String,
        formatLabel: String,
        quality: QualityTier,
        biasY: Double = 0.0,
        displayShortEdge: Int = 0,
    ): ThumbPlan {
        if (sourceWidth <= 0 || sourceHeight <= 0) {
            return ThumbPlan.InvalidSource(
                sourceWidth = sourceWidth,
                sourceHeight = sourceHeight,
                reason = "原图宽或高 ≤ 0：${sourceWidth}×${sourceHeight}",
            )
        }

        if (displayShortEdge < 0) {
            return ThumbPlan.InvalidTarget(
                displayShortEdge = displayShortEdge,
                reason = "目标展示短边 ≤ 0：${displayShortEdge}",
            )
        }
        val targetShortEdge = if (displayShortEdge > 0) displayShortEdge else slot.baseShortEdge
        if (targetShortEdge <= 0) {
            return ThumbPlan.InvalidTarget(
                displayShortEdge = displayShortEdge,
                reason = "目标展示短边 ≤ 0：${displayShortEdge}",
            )
        }

        val density = DensityTier.fromLabel(densityLabel)
            ?: return ThumbPlan.InvalidDensity(
                rawLabel = densityLabel,
                reason = "密度档不在 low / medium / high 表内：${densityLabel}",
            )

        val format = ImageFormat.fromLabel(formatLabel)
            ?: return ThumbPlan.InvalidFormat(
                rawLabel = formatLabel,
                reason = "格式不在 jpeg / png / webp 表内：${formatLabel}",
            )

        val sourceRatio = sourceWidth.toDouble() / sourceHeight.toDouble()
        val targetRatio = slot.ratioWidth.toDouble() / slot.ratioHeight.toDouble()
        val ratioGap = maxOf(sourceRatio, targetRatio) / minOf(sourceRatio, targetRatio)
        val poorAspect = ratioGap > ASPECT_POOR_RATIO

        val crop = computeCrop(sourceWidth, sourceHeight, slot, biasY)
        val target = computeTarget(sourceWidth, sourceHeight, slot, density, targetShortEdge)
        val targetWidth = target.first
        val targetHeight = target.second

        val pixelCount = targetWidth.toLong() * targetHeight.toLong()
        val effectiveCoefficient =
            format.bytesPerPixelAtMaxQuality * quality.qualityLevel / 100.0
        val estimatedBytes = Math.round(pixelCount * effectiveCoefficient)

        val meetsSourceSize = targetWidth <= sourceWidth && targetHeight <= sourceHeight
        val reuseThreshold = Math.round(sourceBytes * REUSE_RATIO)
        val reuseOriginal = estimatedBytes <= reuseThreshold && meetsSourceSize

        val reason = if (reuseOriginal) {
            "预估字节 ${estimatedBytes} ≤ 原字节 ${sourceBytes}×${REUSE_RATIO}（${reuseThreshold}）" +
                " 且目标尺寸 ${targetWidth}×${targetHeight} 未超原图，复用原图"
        } else {
            "预估字节 ${estimatedBytes} 超复用阈值 ${reuseThreshold} 或尺寸 ${targetWidth}×" +
                "${targetHeight} 未被原图 ${sourceWidth}×${sourceHeight} 覆盖，需重压"
        }

        val decided = ThumbPlan.Decided(
            slot = slot,
            crop = crop,
            targetWidth = targetWidth,
            targetHeight = targetHeight,
            quality = quality,
            qualityLevel = quality.qualityLevel,
            format = format,
            estimatedBytes = estimatedBytes,
            reuseOriginal = reuseOriginal,
            reason = reason,
        )

        if (poorAspect) {
            return ThumbPlan.PoorAspect(
                decision = decided,
                sourceRatio = sourceRatio,
                targetRatio = targetRatio,
                reason = "原图比 ${"%.3f".format(sourceRatio)} 与目标比 ${"%.3f".format(targetRatio)}" +
                    " 相差 > ${ASPECT_POOR_RATIO} 倍，裁剪损失较大，仍出裁剪矩形并打标",
            )
        }
        return decided
    }

    /**
     * 算居中裁剪矩形；源比与目标比不一致时，在多出的方向上居中裁，纵向按偏置量浮动。
     *
     * 为什么单独抽出：裁剪几何是纯算术，与密度 / 格式 / 质量决策解耦，便于单测逐边核对。
     */
    private fun computeCrop(
        sourceWidth: Int,
        sourceHeight: Int,
        slot: DisplaySlot,
        biasY: Double,
    ): CropRect {
        val sourceRatio = sourceWidth.toDouble() / sourceHeight.toDouble()
        val targetRatio = slot.ratioWidth.toDouble() / slot.ratioHeight.toDouble()
        val clampedBias = biasY.coerceIn(-1.0, 1.0)

        var left = 0
        var top = 0
        var right = sourceWidth
        var bottom = sourceHeight

        when {
            // 源更宽：裁左右，纵向保留全高；偏置只作用于纵向，横向始终居中。
            sourceRatio > targetRatio -> {
                val cropWidth = Math.round(sourceHeight * targetRatio).toInt().coerceAtMost(sourceWidth)
                val margin = sourceWidth - cropWidth
                left = margin / 2
                right = left + cropWidth
            }

            // 源更高：裁上下，横向保留全宽；偏置在纵向余量内上下浮动。
            sourceRatio < targetRatio -> {
                val cropHeight = Math.round(sourceWidth / targetRatio).toInt().coerceAtMost(sourceHeight)
                val margin = sourceHeight - cropHeight
                val shift = Math.round(clampedBias * BIAS_MAX_FRACTION * margin).toInt()
                top = (margin / 2 - shift).coerceIn(0, margin)
                bottom = top + cropHeight
            }

            // 两比相等：整图即目标比，不裁。
            else -> Unit
        }

        return CropRect(
            left = left,
            top = top,
            right = right,
            bottom = bottom,
            biasApplied = clampedBias,
        )
    }

    /**
     * 算目标像素：短边 = 基准短边 × 密度倍率，再被原图短边封顶；长边按目标比推算并被
     * 原图长边封顶，避免把小图放大失真。
     */
    private fun computeTarget(
        sourceWidth: Int,
        sourceHeight: Int,
        slot: DisplaySlot,
        density: DensityTier,
        baseShortEdge: Int,
    ): Pair<Int, Int> {
        val rawShort = Math.round(baseShortEdge * density.scale).toInt()
        val shortEdge = minOf(rawShort, minOf(sourceWidth, sourceHeight))

        return if (slot.ratioWidth <= slot.ratioHeight) {
            // 竖版 / 方形：宽为短边，长边由高宽比推。
            val width = shortEdge
            val height = Math.round(
                width * slot.ratioHeight.toDouble() / slot.ratioWidth.toDouble()
            ).toInt().coerceAtMost(sourceHeight)
            width to height
        } else {
            // 横版：高为短边，长边由宽高比推。
            val height = shortEdge
            val width = Math.round(
                height * slot.ratioWidth.toDouble() / slot.ratioHeight.toDouble()
            ).toInt().coerceAtMost(sourceWidth)
            width to height
        }
    }
}
