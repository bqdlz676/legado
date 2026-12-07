package io.legado.app.core.host.shearedgeblank

/**
 * 兜底判定宿主：把六类异常入参分别映射到确定兜底对象。
 * 判定优先级在 resolve 注释中写死；任何分支都回填中性哨兵值，
 * 全程不返回 null、不抛异常，同一入参多次解析结果逐字段一致。
 */
class ShearEdgeBlankHost {

    /** 空纸样兜底工厂：幅宽幅长皆零的场景，回填中性方形纸样。 */
    fun emptySample(): BlankFallback {
        // 哨兵值固定取 BlankSpec 中性口径，保证跨批次注记一致。
        return BlankFallback(
            kind = FallbackKind.EMPTY_SAMPLE,
            code = FallbackKind.EMPTY_SAMPLE.code,
            fallbackWidthMm = BlankSpec.NEUTRAL_WIDTH_MM,
            fallbackLengthMm = BlankSpec.NEUTRAL_LENGTH_MM,
            fallbackFold = BlankSpec.NEUTRAL_FOLD,
            fallbackThicknessMm = BlankSpec.NEUTRAL_THICK_MM,
            deterministic = true,
            message = "空纸样兜底：幅面为零，回填中性方形纸样"
        )
    }

    /** 零折叠兜底工厂：折次为零的场景，回填单层展开口径。 */
    fun zeroFold(): BlankFallback {
        // 零折本身合法，但按兜底口径单独留档，提示上游尚未叠层。
        return BlankFallback(
            kind = FallbackKind.ZERO_FOLD,
            code = FallbackKind.ZERO_FOLD.code,
            fallbackWidthMm = BlankSpec.NEUTRAL_WIDTH_MM,
            fallbackLengthMm = BlankSpec.NEUTRAL_LENGTH_MM,
            fallbackFold = BlankSpec.NEUTRAL_FOLD,
            fallbackThicknessMm = BlankSpec.NEUTRAL_THICK_MM,
            deterministic = true,
            message = "零折叠兜底：按单层展开回填中性口径"
        )
    }

    /** 负层厚兜底工厂：厚度录反的场景，回填中性纸厚。 */
    fun negativeThickness(): BlankFallback {
        // 负厚度没有物理意义，不沿用脏值，统一回中性厚度并标注类别。
        return BlankFallback(
            kind = FallbackKind.NEGATIVE_THICKNESS,
            code = FallbackKind.NEGATIVE_THICKNESS.code,
            fallbackWidthMm = BlankSpec.NEUTRAL_WIDTH_MM,
            fallbackLengthMm = BlankSpec.NEUTRAL_LENGTH_MM,
            fallbackFold = BlankSpec.NEUTRAL_FOLD,
            fallbackThicknessMm = BlankSpec.NEUTRAL_THICK_MM,
            deterministic = true,
            message = "负层厚兜底：厚度方向录反，回填中性纸厚"
        )
    }

    /** 全 NaN 兜底工厂：浮点缺失的场景，全套哨兵值回填。 */
    fun allNaN(): BlankFallback {
        // NaN 不能参与任何乘法；这里只回填中性值，不推断缺失量。
        return BlankFallback(
            kind = FallbackKind.ALL_NAN,
            code = FallbackKind.ALL_NAN.code,
            fallbackWidthMm = BlankSpec.NEUTRAL_WIDTH_MM,
            fallbackLengthMm = BlankSpec.NEUTRAL_LENGTH_MM,
            fallbackFold = BlankSpec.NEUTRAL_FOLD,
            fallbackThicknessMm = BlankSpec.NEUTRAL_THICK_MM,
            deterministic = true,
            message = "全NaN兜底：数值缺失，回填全套中性哨兵"
        )
    }

    /** 极巨兜底工厂：超出上限或无穷大的场景，回填中性幅面。 */
    fun extremeHuge(): BlankFallback {
        // 极巨多为单位错位或倍率溢出；不沿用超大值，回中性幅面防爆量。
        return BlankFallback(
            kind = FallbackKind.EXTREME_HUGE,
            code = FallbackKind.EXTREME_HUGE.code,
            fallbackWidthMm = BlankSpec.NEUTRAL_WIDTH_MM,
            fallbackLengthMm = BlankSpec.NEUTRAL_LENGTH_MM,
            fallbackFold = BlankSpec.NEUTRAL_FOLD,
            fallbackThicknessMm = BlankSpec.NEUTRAL_THICK_MM,
            deterministic = true,
            message = "极巨兜底：超出口径上限，回填中性幅面"
        )
    }

    /** 极微兜底工厂：低于下限的场景，回填中性幅面。 */
    fun extremeTiny(): BlankFallback {
        // 极微多为占位脏值或细碎录入；同样回中性幅面，不参与正常形制推算。
        return BlankFallback(
            kind = FallbackKind.EXTREME_TINY,
            code = FallbackKind.EXTREME_TINY.code,
            fallbackWidthMm = BlankSpec.NEUTRAL_WIDTH_MM,
            fallbackLengthMm = BlankSpec.NEUTRAL_LENGTH_MM,
            fallbackFold = BlankSpec.NEUTRAL_FOLD,
            fallbackThicknessMm = BlankSpec.NEUTRAL_THICK_MM,
            deterministic = true,
            message = "极微兜底：低于口径下限，回填中性幅面"
        )
    }

    /**
     * 主入口：按固定优先级识别六类兜底并回填哨兵。
     * 优先级写死：NaN → 无穷/超上限 → 空纸样 → 零折叠 → 负层厚 → 极微 → 正常。
     * 理由：NaN 与无穷属于数值类别错误，先于量纲判定；空纸样是零幅面，
     * 先于极小值判定以免被极微吞并；同类之间不互相覆盖，保证每类都可被单独命中。
     */
    fun resolve(input: BlankInput): BlankFallback {
        // 第一优先：任一边长或厚度为 NaN，归全 NaN 兜底。
        if (input.widthMm.isNaN() || input.lengthMm.isNaN() || input.layerThicknessMm.isNaN()) {
            return allNaN()
        }
        // 第二优先：任一值为无穷或超过上限，归极巨兜底；无穷乘爆是最需先挡的风险。
        if (!input.widthMm.isFinite() || !input.lengthMm.isFinite() ||
            input.widthMm > BlankSpec.MAX_DIM_MM || input.lengthMm > BlankSpec.MAX_DIM_MM ||
            input.layerThicknessMm > BlankSpec.MAX_DIM_MM
        ) {
            return extremeHuge()
        }
        // 第三优先：两边幅长皆零，归空纸样；在极微之前判，避免零幅面被极微吞并。
        if (input.widthMm == 0.0 && input.lengthMm == 0.0) {
            return emptySample()
        }
        // 第四优先：折次为零，归零折叠兜底；折次本身不涉浮点，单列类别。
        if (input.foldCount == BlankSpec.NEUTRAL_FOLD) {
            return zeroFold()
        }
        // 第五优先：单层厚度为负，归负层厚兜底；负厚是方向录反。
        if (input.layerThicknessMm < 0.0) {
            return negativeThickness()
        }
        // 第六优先：任一边长低于下限，归极微兜底。
        if (input.widthMm < BlankSpec.MIN_DIM_MM || input.lengthMm < BlankSpec.MIN_DIM_MM) {
            return extremeTiny()
        }
        // 以上都未命中：入参合法，返回正常出参，哨兵字段回填原始中性口径。
        return BlankFallback(
            kind = FallbackKind.OK,
            code = FallbackKind.OK.code,
            fallbackWidthMm = input.widthMm,
            fallbackLengthMm = input.lengthMm,
            fallbackFold = input.foldCount,
            fallbackThicknessMm = input.layerThicknessMm,
            deterministic = true,
            message = "入参合法，未触发兜底"
        )
    }

    /** 批量解析：逐条复用 resolve，单条触发兜底不影响其他条目，顺序与入参一致。 */
    fun resolveBatch(inputs: List<BlankInput>): List<BlankFallback> {
        // 空批次返空表；适用条件：尚未选入纸样的空态台账。
        if (inputs.isEmpty()) return emptyList()
        // 逐条映射；Host 无跨条状态，批次结果与逐条连算等价。
        return inputs.map { resolve(it) }
    }

    /** 确定性自检：兜底对象恒为确定值；同一入参解析两次逐字段相等。 */
    fun resolveTwice(input: BlankInput): Pair<BlankFallback, BlankFallback> {
        // 第一次与第二次各解析一遍；无随机无缓存，结果同源同值。
        val first = resolve(input)
        val second = resolve(input)
        return first to second
    }

    /** 类别直判出口：只返回命中的兜底类别，不带哨兵字段；供需要类别标签的调用点使用。 */
    fun kindOf(input: BlankInput): FallbackKind {
        // 复用 resolve 主链路；类别判定与哨兵回填同源，避免两套口径分叉。
        return resolve(input).kind
    }

    /** 中性纸样出口：返回一套固定中性哨兵，供上游在兜底前预渲染占位。 */
    fun neutralSheet(): BlankFallback {
        // 与空纸样工厂哨兵一致；语义上表示“先铺一张中性白纸”。
        return BlankFallback(
            kind = FallbackKind.OK,
            code = FallbackKind.OK.code,
            fallbackWidthMm = BlankSpec.NEUTRAL_WIDTH_MM,
            fallbackLengthMm = BlankSpec.NEUTRAL_LENGTH_MM,
            fallbackFold = BlankSpec.NEUTRAL_FOLD,
            fallbackThicknessMm = BlankSpec.NEUTRAL_THICK_MM,
            deterministic = true,
            message = "中性占位纸样"
        )
    }

    /** 按类别分组出口：把一批解析结果按兜底类别归组，便于台账分桶查看。 */
    fun groupByKind(fallbacks: List<BlankFallback>): Map<FallbackKind, List<BlankFallback>> {
        // 空批次返空表；分组键为枚举本身，不暴露可变集合。
        if (fallbacks.isEmpty()) return emptyMap()
        return fallbacks.groupBy { it.kind }
    }

    /** 六类兜底工厂清单出口：返回六种兜底的类别编号，供 Stats 与测试核对覆盖度。 */
    fun fallbackKinds(): List<FallbackKind> {
        // 按兜底触发顺序列出；OK 正常类不计入兜底清单。
        return listOf(
            FallbackKind.EMPTY_SAMPLE,
            FallbackKind.ZERO_FOLD,
            FallbackKind.NEGATIVE_THICKNESS,
            FallbackKind.ALL_NAN,
            FallbackKind.EXTREME_HUGE,
            FallbackKind.EXTREME_TINY
        )
    }
}
