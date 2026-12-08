package io.legado.app.core.host.candlestep

/**
 * 烛焰高度分阶宿主：五阶边界写死，落阶判定等值归上阶。
 * 适用条件：高度为非负有限实数；非法输入返回错误码快照，不抛异常。
 * 为什么边界不做成配置：五阶口径是规格写死的物理档位，运行时改动会让历史阶位无法回源对账。
 */
class CandleStepHost {

    /** 主入口：高度 → 阶快照；五档边界与等值归属只此一处查表，录入侧不另造档位，保证历史阶位可回源对账。 */
    fun classify(height: Double): CandleStepModel {
        if (!height.isFinite()) {
            return CandleStepModel.invalid(height, CandleStepModel.ERR_NAN, "高度非有限数值")
        }
        if (height < 0.0) {
            return CandleStepModel.invalid(height, CandleStepModel.ERR_NEGATIVE, "高度不允许为负")
        }
        if (height > CandleStepModel.MAX_HEIGHT) {
            return CandleStepModel.invalid(height, CandleStepModel.ERR_OUT_OF_RANGE, "高度超量程")
        }
        val index = resolveIndex(height)
        return CandleStepModel(
            height = height,
            levelIndex = index,
            levelName = CandleStepModel.LEVEL_NAMES[index],
            lowerBound = CandleStepModel.LOWER_BOUNDS[index],
            upperBound = CandleStepModel.UPPER_BOUNDS[index],
            errorCode = 0,
            errorMessage = ""
        )
    }

    /**
     * 落阶：从低到高找第一个"上界 > height"的阶。
     * 等值归属写死：边界值不落入下界阶，例如 1.0 归芯、2.5 归苗、4.0 归焰、6.0 归炬。
     */
    private fun resolveIndex(height: Double): Int {
        for (i in CandleStepModel.UPPER_BOUNDS.indices) {
            if (height < CandleStepModel.UPPER_BOUNDS[i]) {
                return i
            }
        }
        return CandleStepModel.UPPER_BOUNDS.lastIndex
    }

    /** 批量分类：逐条独立，返回条数与入参守恒，单条非法不连累其余。 */
    fun classifyAll(heights: List<Double>): List<CandleStepModel> =
        heights.map { classify(it) }

    /** 阶边界表导出：供上层 UI 与测试核对写死口径，不返回可变内部表。 */
    fun boundaries(): List<Triple<String, Double, Double>> =
        CandleStepModel.LEVEL_NAMES.indices.map { i ->
            Triple(
                CandleStepModel.LEVEL_NAMES[i],
                CandleStepModel.LOWER_BOUNDS[i],
                CandleStepModel.UPPER_BOUNDS[i]
            )
        }

    /** 相邻阶判读：两高度是否落在同一阶，供连续性校验与排序分组复用。 */
    fun sameLevel(a: CandleStepModel, b: CandleStepModel): Boolean =
        a.isValid && b.isValid && a.levelIndex == b.levelIndex

    /**
     * 阶高比较：序号大者阶位高；非法条目视为最低，不参与有效阶位比较。
     * 返回负数表示 a 低于 b，正数表示 a 高于 b，与 Kotlin 比较器口径一致。
     */
    fun compareLevel(a: CandleStepModel, b: CandleStepModel): Int {
        val ai = if (a.isValid) a.levelIndex else -1
        val bi = if (b.isValid) b.levelIndex else -1
        return ai.compareTo(bi)
    }

    /** 是否落在写死边界上：边界值共四个（1.0/2.5/4.0/6.0），供等值归属专项测试。 */
    fun isBoundary(height: Double): Boolean =
        CandleStepModel.UPPER_BOUNDS.dropLast(1).any { it == height }

    /**
     * 找最近边界：高度低于最低边界返回 1.0，高于最高边界返回 6.0；
     * 适用条件：UI 做档位吸附提示，不改变原始高度的落阶结果。
     */
    fun nearestBoundary(height: Double): Double {
        val rails = CandleStepModel.UPPER_BOUNDS.dropLast(1)
        if (height <= rails.first()) return rails.first()
        if (height >= rails.last()) return rails.last()
        return rails.minByOrNull { kotlin.math.abs(it - height) } ?: rails.first()
    }

    /** 按序号取阶名；越界返回空串，保证外部索引探测不抛异常。 */
    fun levelNameAt(index: Int): String =
        CandleStepModel.LEVEL_NAMES.getOrElse(index) { "" }

    /**
     * 按阶位分组：返回 阶序号 → 条目列表，空阶位也给空表，便于 UI 逐档渲染。
     * 适用条件：一批已分类结果做档位分布展示；非法条目不进任何分组。
     */
    fun groupByLevel(models: List<CandleStepModel>): Map<Int, List<CandleStepModel>> {
        val groups = LinkedHashMap<Int, MutableList<CandleStepModel>>()
        for (i in CandleStepModel.LEVEL_NAMES.indices) groups[i] = mutableListOf()
        for (model in models) {
            if (model.isValid) groups[model.levelIndex]?.add(model)
        }
        return groups.mapValues { it.value.toList() }
    }

    /** 是否进阶：b 阶位高于 a；任一非法返回 false，避免把非法条目算成进阶。 */
    fun advanced(from: CandleStepModel, to: CandleStepModel): Boolean =
        from.isValid && to.isValid && to.levelIndex > from.levelIndex

    /** 高度单项预检：返回错误码，全合法返回 0，与主入口口径一致。 */
    fun heightErrorCode(height: Double): Int = when {
        !height.isFinite() -> CandleStepModel.ERR_NAN
        height < 0.0 -> CandleStepModel.ERR_NEGATIVE
        height > CandleStepModel.MAX_HEIGHT -> CandleStepModel.ERR_OUT_OF_RANGE
        else -> 0
    }

    /** 阶位文案汇总：返回 "名[下界,上界)" 列表，供档位说明直接展示，不改写边界数值。 */
    fun levelDescriptions(): List<String> = boundaries().map { (name, lo, hi) ->
        "$name[${formatBound(lo)},${formatBound(hi)})"
    }

    /**
     * 单批主导阶序号：与 Stats 同口径，Host 层可直接查一批结果的主流档位。
     * 并列时取序号较小者；无合法条目返回 -1。
     */
    fun dominantLevel(models: List<CandleStepModel>): Int {
        val tally = IntArray(CandleStepModel.LEVEL_NAMES.size)
        for (model in models) {
            if (model.isValid) tally[model.levelIndex] += 1
        }
        if (tally.sum() == 0) return -1
        var best = 0
        for (i in tally.indices) {
            if (tally[i] > tally[best]) best = i
        }
        return best
    }

    /** 两高度阶位差：正数表示后者更高，非法返回 0，供进阶幅度提示复用。 */
    fun levelGap(a: CandleStepModel, b: CandleStepModel): Int =
        if (a.isValid && b.isValid) b.levelIndex - a.levelIndex else 0

    /** 边界格式化：正负无穷分别写成 -∞/+∞，有限值按原值转字符串。 */
    private fun formatBound(value: Double): String = when {
        value.isInfinite() && value > 0.0 -> "+∞"
        value.isInfinite() -> "-∞"
        else -> value.toString()
    }

    /** 高度是否直接落炬阶：跳过造快照的快捷判读，供高亮提示复用。 */
    fun isTorchHeight(height: Double): Boolean = classify(height).isTorch

    /** 边界条数：写死四个内边界，供测试核对归属边界清单。 */
    fun boundaryCount(): Int = CandleStepModel.UPPER_BOUNDS.size - 1

    /** 一批高度中非法条目数：与 Stats 口径一致，Host 层可直接预检脏数据规模。 */
    fun invalidHeights(heights: List<Double>): Int =
        heights.count { classify(it).errorCode != 0 }

    /** 一批高度的合法条目数：= 总数 - 非法数，与 invalidHeights 互补。 */
    fun validHeights(heights: List<Double>): Int = heights.size - invalidHeights(heights)

    /** 阶位序号是否有效：0..4 区间判读，供外部索引探活。 */
    fun isValidLevelIndex(index: Int): Boolean =
        index in CandleStepModel.LEVEL_NAMES.indices

    /** 一批结果的阶位差序列：相邻条目进阶幅度，供趋势折线复用；非法对差为 0。 */
    fun levelGapSequence(models: List<CandleStepModel>): List<Int> =
        models.zipWithNext { a, b -> levelGap(a, b) }

    /** 一批高度的均值高度：仅汇总合法条目，非法条目不计入分母；全非法返回 NaN。 */
    fun averageValidHeight(heights: List<Double>): Double {
        val valid = heights.filter { heightErrorCode(it) == 0 }
        if (valid.isEmpty()) return Double.NaN
        return valid.sum() / valid.size
    }
}
