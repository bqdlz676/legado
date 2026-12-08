package io.legado.app.core.host.screenstep

// 宿主件：把落阶动作折叠成状态，校验、区间判定与注记文案都收敛在这里。
// 只输出 State 与 Action；纯 JVM，无平台依赖。

/**
 * 遮蔽阶宿主。
 * 宿主保留当前状态，连续落阶之间可回显上一档；复位动作回到空态。
 * 为什么状态留在宿主：落阶与复位是带先后顺序的动作，集中在宿主才能回显当前档，
 * 纯 JVM 折叠不挂平台时钟与随机源。
 */
class ScreenStepHost {

    // 当前状态，初始为空态
    private var state: ScreenStepState = ScreenStepState.Idle

    /** 读取当前状态快照（不可变）。 */
    fun state(): ScreenStepState = state

    /**
     * 动作入口：Classify 触发落阶，Reset 回空态。
     * 分支两条语句以上加花括号，避免单语句分支吞掉赋值。
     */
    fun act(action: ScreenStepAction): ScreenStepState {
        return when (action) {
            is ScreenStepAction.Classify -> {
                state = classify(action.spec)
                state
            }
            ScreenStepAction.Reset -> {
                state = ScreenStepState.Idle
                state
            }
        }
    }

    /**
     * 对外落阶入口：先校验，合法才落阶；非法返回 Failed，不抛异常。
     */
    fun classify(spec: ScreenStepSpec): ScreenStepState {
        val err = validate(spec.transparency)
        return if (err == ScreenStepErr.OK) {
            val rank = classifyRank(spec.transparency)
            val result = ScreenStepResult(
                rank = rank,
                bandLow = rank.low,
                bandHigh = rank.high,
                transparency = spec.transparency,
                err = ScreenStepErr.OK
            )
            ScreenStepState.Ranked(spec, result)
        } else {
            ScreenStepState.Failed(spec, err)
        }
    }

    /**
     * 校验透光率：先拦脏值，再拦越界。
     * 为什么先脏值后越界：NaN 与任何边界比较都为 false，必须先排除，
     * 否则越界判断会被绕过。
     */
    fun validate(t: Double): ScreenStepErr {
        if (t.isNaN() || t.isInfinite()) {
            return ScreenStepErr.TRANSPARENCY_NAN
        }
        if (t < ScreenStepConstants.MIN_TRANSPARENCY || t > ScreenStepConstants.MAX_TRANSPARENCY) {
            return ScreenStepErr.OUT_OF_RANGE
        }
        return ScreenStepErr.OK
    }

    /**
     * 落阶判定：从最顶阶向下比较，先命中的区间即结果。
     * 归属约定与 Model 注释一致：左闭右开，等值归低阶（更透光一档）。
     * 例如 0.08 不进不透阶，而进重遮阶；0.80 进全透阶。
     */
    fun classifyRank(t: Double): ScreenStepRank {
        return when {
            t >= ScreenStepRank.TRANSPARENT.low -> ScreenStepRank.TRANSPARENT
            t >= ScreenStepRank.SEMI.low -> ScreenStepRank.SEMI
            t >= ScreenStepRank.SLIGHT.low -> ScreenStepRank.SLIGHT
            t >= ScreenStepRank.HEAVY.low -> ScreenStepRank.HEAVY
            else -> ScreenStepRank.OPAQUE
        }
    }

    /** 返回某阶的区间端点：下界含、上界不含（全透阶上界含 1.0）。 */
    fun bandOf(rank: ScreenStepRank): Pair<Double, Double> {
        return rank.low to rank.high
    }

    /**
     * 从轻到重的序号：全透=0，不透=4，供排序与相邻阶计算。
     * 序号顺序与 LIGHT_TO_HEAVY 表一致，不另造一套顺序。
     */
    fun orderIndex(rank: ScreenStepRank): Int {
        return ScreenStepRank.LIGHT_TO_HEAVY.indexOf(rank)
    }

    /** 更轻一档；已是全透时返回 null，表示没有更轻阶。 */
    fun lighter(rank: ScreenStepRank): ScreenStepRank? {
        val index = orderIndex(rank)
        return if (index > 0) ScreenStepRank.LIGHT_TO_HEAVY[index - 1] else null
    }

    /** 更重一档；已是不透时返回 null，表示没有更重阶。 */
    fun heavier(rank: ScreenStepRank): ScreenStepRank? {
        val index = orderIndex(rank)
        return if (index < ScreenStepRank.LIGHT_TO_HEAVY.size - 1) {
            ScreenStepRank.LIGHT_TO_HEAVY[index + 1]
        } else {
            null
        }
    }

    /**
     * 生成中文注记：档位名加区间段，供界面直接展示。
     * 文案与判定同源，避免界面各写一套导致档位措辞漂移。
     */
    fun describe(result: ScreenStepResult): String {
        val percent = (result.transparency * 100.0).toInt()
        return "${result.rank.label}（透光${percent}%，区间 ${"%.2f".format(result.bandLow)}–${"%.2f".format(result.bandHigh)}）"
    }

    /** 检查某透光率是否落在指定阶区间内（含下界、不含上界）。 */
    fun inBand(rank: ScreenStepRank, t: Double): Boolean {
        return t >= rank.low && t < rank.high || (rank == ScreenStepRank.TRANSPARENT && t <= rank.high)
    }

    /** 入参是否合法：供调用方在落阶前快速判断，不构造状态对象。 */
    fun isValid(t: Double): Boolean {
        return validate(t) == ScreenStepErr.OK
    }

    /** 按展示名反查档位；找不到返回 null，不抛异常。 */
    fun rankByLabel(label: String): ScreenStepRank? {
        return ScreenStepRank.values().firstOrNull { it.label == label }
    }

    /** 全部档位与区间表：供界面一次性渲染档位图例，顺序从轻到重。 */
    fun bands(): List<Triple<ScreenStepRank, Double, Double>> {
        return ScreenStepRank.LIGHT_TO_HEAVY.map { Triple(it, it.low, it.high) }
    }

    /**
     * 两档衔接间隔：下段下界减上段上界。
     * 本口径五段首尾相接，间隔应为 0；抽出方法便于口径改动后自检断点。
     */
    fun gapBetween(lighter: ScreenStepRank, heavier: ScreenStepRank): Double {
        return heavier.low - lighter.high
    }
}
