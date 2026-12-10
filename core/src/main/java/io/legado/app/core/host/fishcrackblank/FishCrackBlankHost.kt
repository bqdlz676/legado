package io.legado.app.core.host.fishcrackblank

/**
 * 六种兜底情形入口（fishcrackblank Host）。
 *
 * 分类顺序在 [resolve] 中写死，先判 NaN 再判负值、空值、零膛深、越界、过小。
 * 每一类都产出归一后的安全尺寸，调用方永远拿不到 null 或异常。
 */
class FishCrackBlankHost {

    /**
     * 解析输入并归一分兜底结果。
     *
     * 判定顺序的理由：
     * 1. NaN 先判：NaN 与任何值比较都不成立，放后面会漏判；
     * 2. 负值其次：负鱼长是上游符号错误，优先于区间判断；
     * 3. 三参皆空判空鱼身，避免把空输入误当成零膛深；
     * 4. 零膛深单独成类，腔室未形成与尺寸偏小性质不同；
     * 5. 先查超上限再查低于下限，两类越界不混记。
     */
    fun resolve(
        length: Double,
        belly: Double,
        depth: Double
    ): FishCrackBlankModel {
        val anyNaN = length.isNaN() || belly.isNaN() || depth.isNaN()
        val allNaN = length.isNaN() && belly.isNaN() && depth.isNaN()
        if (anyNaN) {
            val note = if (allNaN) "三项参数均为 NaN，已回退默认尺寸" else "部分参数为 NaN，缺失项按默认尺寸兜底"
            return FishCrackBlankModel(
                category = BlankCategory.ALL_NAN,
                safeLength = FishCrackBounds.DEFAULT_LENGTH,
                safeBelly = FishCrackBounds.DEFAULT_BELLY,
                safeDepth = FishCrackBounds.DEFAULT_DEPTH,
                note = note,
                isFallback = true
            )
        }
        if (length < 0.0) {
            return FishCrackBlankModel(
                category = BlankCategory.NEG_LENGTH,
                safeLength = FishCrackBounds.LENGTH_MIN,
                safeBelly = clampBelly(belly),
                safeDepth = clampDepth(depth),
                note = "鱼长为负，已按最小鱼长兜底",
                isFallback = true
            )
        }
        if (length == 0.0 && belly == 0.0 && depth == 0.0) {
            return FishCrackBlankModel(
                category = BlankCategory.EMPTY_BODY,
                safeLength = FishCrackBounds.DEFAULT_LENGTH,
                safeBelly = FishCrackBounds.DEFAULT_BELLY,
                safeDepth = FishCrackBounds.DEFAULT_DEPTH,
                note = "鱼身三参皆空，按常规尺寸占位",
                isFallback = true
            )
        }
        if (depth == FishCrackBounds.DEPTH_MIN) {
            return FishCrackBlankModel(
                category = BlankCategory.ZERO_DEPTH,
                safeLength = clampLength(length),
                safeBelly = clampBelly(belly),
                safeDepth = FishCrackBounds.DEFAULT_DEPTH,
                note = "膛深为零，腔室未形成，按默认膛深占位",
                isFallback = true
            )
        }
        val huge = length > FishCrackBounds.LENGTH_MAX ||
            belly > FishCrackBounds.BELLY_MAX ||
            depth > FishCrackBounds.DEPTH_MAX
        if (huge) {
            return FishCrackBlankModel(
                category = BlankCategory.HUGE,
                safeLength = clampLength(length),
                safeBelly = clampBelly(belly),
                safeDepth = clampDepth(depth),
                note = "尺寸超出上限，已压到上限内",
                isFallback = true
            )
        }
        val tiny = length < FishCrackBounds.LENGTH_MIN ||
            belly < FishCrackBounds.BELLY_MIN ||
            depth < FishCrackBounds.DEPTH_MIN
        if (tiny) {
            return FishCrackBlankModel(
                category = BlankCategory.TINY,
                safeLength = clampLength(length),
                safeBelly = clampBelly(belly),
                safeDepth = clampDepth(depth),
                note = "尺寸低于下限，已提到下限以上",
                isFallback = true
            )
        }
        return FishCrackBlankModel(
            category = BlankCategory.NORMAL,
            safeLength = length,
            safeBelly = belly,
            safeDepth = depth,
            note = "入参正常",
            isFallback = false
        )
    }

    /**
     * 判断是否任一项超出上限。
     *
     * 单列谓词供边界复核：超上限归极巨，裁剪策略与极微不同，
     * 拆开判断避免在汇总时重复写区间比较。
     */
    fun isAboveUpper(length: Double, belly: Double, depth: Double): Boolean {
        return length > FishCrackBounds.LENGTH_MAX ||
            belly > FishCrackBounds.BELLY_MAX ||
            depth > FishCrackBounds.DEPTH_MAX
    }

    /**
     * 判断是否任一项低于下限（正值偏小）。
     *
     * 膛低下限为零，零膛深已单独成类，这里只抓真正小于下限的正值；
     * NaN 与负值在 [resolve] 前序分支已处理，谓词内不再重复判。
     */
    fun isBelowLower(length: Double, belly: Double, depth: Double): Boolean {
        return length < FishCrackBounds.LENGTH_MIN ||
            belly < FishCrackBounds.BELLY_MIN ||
            depth < FishCrackBounds.DEPTH_MIN
    }

    /**
     * 触发越界的参数名清单。
     *
     * 逐项比对上下限，返回越界参数名（鱼长 / 腹径 / 膛深），便于定位是哪一项入参异常。
     * NaN 已在 resolve 前置分支拦截，本方法只比较有限数值；未越界返回空清单。
     */
    fun outOfRangeParams(length: Double, belly: Double, depth: Double): List<String> {
        val params = mutableListOf<String>()
        if (length > FishCrackBounds.LENGTH_MAX || length < FishCrackBounds.LENGTH_MIN) {
            params.add("鱼长")
        }
        if (belly > FishCrackBounds.BELLY_MAX || belly < FishCrackBounds.BELLY_MIN) {
            params.add("腹径")
        }
        if (depth > FishCrackBounds.DEPTH_MAX || depth < FishCrackBounds.DEPTH_MIN) {
            params.add("膛深")
        }
        return params
    }

    /**
     * 安全尺寸一句话描述。
     *
     * 把归一后的三参拼成“长 × 腹径 × 膛深”的确定字符串，
     * 供注记直接引用；非法分支已在 resolve 内归一，这里不再判空。
     */
    fun profileText(model: FishCrackBlankModel): String {
        return "${model.safeLength} × ${model.safeBelly} × ${model.safeDepth} 毫米"
    }

    /** 兜底严重度文字：2 为重，1 为轻，0 为正常。 */
    fun severityLabel(model: FishCrackBlankModel): String {
        return when (model.category.severity) {
            2 -> "重兜底"
            1 -> "轻兜底"
            else -> "正常"
        }
    }

    /** 鱼长裁剪到允许区间；NaN 在上游已拦，这里只夹上下限。 */
    private fun clampLength(value: Double): Double {
        return value.coerceIn(FishCrackBounds.LENGTH_MIN, FishCrackBounds.LENGTH_MAX)
    }

    /** 腹径裁剪到允许区间。 */
    private fun clampBelly(value: Double): Double {
        return value.coerceIn(FishCrackBounds.BELLY_MIN, FishCrackBounds.BELLY_MAX)
    }

    /** 膛深裁剪到允许区间；膛低下限为零。 */
    private fun clampDepth(value: Double): Double {
        return value.coerceIn(FishCrackBounds.DEPTH_MIN, FishCrackBounds.DEPTH_MAX)
    }
}
