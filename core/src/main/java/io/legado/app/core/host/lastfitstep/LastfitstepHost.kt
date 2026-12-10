package io.legado.app.core.host.lastfitstep

/**
 * 纳底分阶 Host：层数 → 厚薄档 → 工序阶段的判定入口。
 * 为什么判定链固定三段：先挡非法值，再定厚薄档，最后落工序阶段；段间口径不互相渗透。
 * 适用条件：无状态可并发；非法层数返回错误对象，禁止抛异常。
 */
class LastfitstepHost {

    /**
     * 主入口：给出层数对应的档位与落阶结果。
     * 为什么入参用 Double：测试与上游可能传入估读值，先有限性校验再转整层数。
     * 适用条件：任意 Double 均可传入；非法情况兜底返回错误结果。
     */
    fun judge(layers: Double): LastfitstepStepResult {
        val code = validate(layers)
        if (code != LastfitstepError.OK) {
            return LastfitstepStepResult(
                ok = false,
                errorCode = code,
                errorMessage = messageOf(code),
                layers = 0,
                grade = null,
                stage = null,
                reason = "层数非法，不参与分阶"
            )
        }
        val intLayers = layers.toInt()
        val grade = gradeOf(intLayers)
        val stage = grade.anchorStage
        return LastfitstepStepResult(
            ok = true,
            errorCode = LastfitstepError.OK,
            errorMessage = "分阶完成",
            layers = intLayers,
            grade = grade,
            stage = stage,
            reason = reasonOf(grade, intLayers)
        )
    }

    /**
     * 合法性校验：有限性 → 下限 → 上限，顺序短路。
     * 为什么先挡非有限值：NaN 与任何区间比较都为 false，不先挡会误落超上限错误码。
     */
    fun validate(layers: Double): Int {
        if (!layers.isFinite()) {
            return LastfitstepError.ERR_NAN
        }
        if (layers < LastfitstepBounds.LAYERS_MIN) {
            return LastfitstepError.ERR_NEG
        }
        if (layers > LastfitstepBounds.LAYERS_MAX) {
            return LastfitstepError.ERR_OVER
        }
        return LastfitstepError.OK
    }

    /**
     * 档位归属：逐级 <= 比较，边界值随低档。
     * 为什么用 <= 从上到下落档：3 归薄底、5 归中薄、7 归厚底，与 Model 中写死的归属口径一致；
     * 若改成 < 边界值就会跨入高档，备料口径随之漂移，因此这里不许换成开区间。
     */
    fun gradeOf(layers: Int): LastfitstepGrade = when {
        layers <= LastfitstepGrade.THIN.maxLayers -> LastfitstepGrade.THIN
        layers <= LastfitstepGrade.MEDIUM_THIN.maxLayers -> LastfitstepGrade.MEDIUM_THIN
        layers <= LastfitstepGrade.THICK.maxLayers -> LastfitstepGrade.THICK
        else -> LastfitstepGrade.EXTRA_THICK
    }

    /**
     * 工序阶段链：按生产先后返回五阶。
     * 为什么返回枚举列表：排产界面按链渲染，不允许调用方自行拼顺序。
     */
    fun stageChain(): List<LastfitstepStage> = LastfitstepStage.values().sortedBy { it.order }

    /**
     * 下一阶工序：末阶之后返回 null 表示成品收尾，不再排后续工序。
     * 为什么末阶返回 null 而不是回环：定型后回纳鞋底属于返工，正常流程不允许自循环。
     */
    fun nextStage(stage: LastfitstepStage): LastfitstepStage? {
        val chain = stageChain()
        val index = chain.indexOf(stage)
        return chain.getOrNull(index + 1)
    }

    /**
     * 档位备注：写明边界归属与落阶理由，供工艺单留痕。
     */
    fun reasonOf(grade: LastfitstepGrade, layers: Int): String {
        val boundary = LastfitstepBounds.BOUNDARIES.contains(layers)
        val tag = if (boundary) "恰在边界，按口径归低档" else "档内取值"
        return "$tag；${grade.label}档落${grade.anchorStage.label}阶"
    }

    /** 错误码转中文说明，未知码回退通用描述，不返回 null。 */
    fun messageOf(code: Int): String = when (code) {
        LastfitstepError.OK -> "正常"
        LastfitstepError.ERR_NAN -> "层数含 NaN 或无穷大"
        LastfitstepError.ERR_NEG -> "层数小于 1，不成底"
        LastfitstepError.ERR_OVER -> "层数超过 20，超出厚底上限"
        else -> "未知分阶错误"
    }

    /**
     * 是否触及档间边界值。
     * 为什么单独暴露：边界用例是验收重点，统计与测试都要能直接识别。
     */
    fun isBoundary(layers: Int): Boolean = LastfitstepBounds.BOUNDARIES.contains(layers)

    /**
     * 档位单条工时：直接取枚举上登记的工时口径。
     * 为什么不在 Host 重算：工时是档位属性，与档位定义同处维护，避免两处漂移。
     */
    fun workloadOf(grade: LastfitstepGrade): Double = grade.workloadHours

    /**
     * 从打袼褙到落阶阶段的工序段：供排产列出该档要走过的完整链条。
     * 为什么截取到落阶阶段：薄底只走到纳鞋底，特厚要走到定型，段长随档位变化。
     */
    fun stagesUpTo(grade: LastfitstepGrade): List<LastfitstepStage> {
        val chain = stageChain()
        val anchorIndex = chain.indexOf(grade.anchorStage)
        return chain.subList(0, anchorIndex + 1)
    }

    /**
     * 档位厚薄排序：按层数下限从小到大比较。
     * 为什么提供比较器：批次复盘要按厚薄排档位，不依赖枚举声明顺序。
     */
    fun compareGrade(a: LastfitstepGrade, b: LastfitstepGrade): Int =
        a.minLayers.compareTo(b.minLayers)

    /**
     * 按档码反查档位：未知码返回 null，供上游容错调用。
     * 为什么返回可空：档码来自外部记录，查不到不应抛异常。
     */
    fun gradeByCode(code: String): LastfitstepGrade? =
        LastfitstepGrade.values().firstOrNull { it.code == code }

    /**
     * 档位区间描述：生成“min–max 层”的工艺单文案。
     * 为什么单独成方法：文案口径集中，避免下游各拼一档位区间。
     */
    fun gradeRangeText(grade: LastfitstepGrade): String =
        "${grade.minLayers}–${grade.maxLayers} 层"

    /**
     * 生成排产计划：在判定结果之上附工时与工序段。
     * 为什么不并入 judge：判定结果是口径结论，计划记录是排产视图，拆分便于各自演进。
     */
    fun scheduleOf(layers: Double): LastfitstepSchedule? {
        val result = judge(layers)
        val grade = result.grade ?: return null
        return LastfitstepSchedule(
            layers = result.layers,
            grade = grade,
            stage = result.stage ?: grade.anchorStage,
            workloadHours = grade.workloadHours,
            chain = stagesUpTo(grade)
        )
    }

    /**
     * 阶段在链条中的序号：末阶返回链条长度，供进度条定位。
     */
    fun stageIndexOf(stage: LastfitstepStage): Int = stageChain().indexOf(stage)

    /** 全部档位：按厚薄顺序返回，供档位下拉与对照。 */
    fun allGrades(): List<LastfitstepGrade> =
        LastfitstepGrade.values().sortedWith { a, b -> compareGrade(a, b) }

    /**
     * 单条预计工时：由档位工时直接给出，非法层数返回 0。
     */
    fun estimateLeadTime(layers: Double): Double {
        val schedule = scheduleOf(layers) ?: return 0.0
        return schedule.workloadHours
    }

    /**
     * 档位相邻关系：返回比指定档位薄一档的档位，薄底返回 null。
     * 为什么提供相邻档：备料翻档时要看上一档薄到什么程度。
     */
    fun thinnerNeighbor(grade: LastfitstepGrade): LastfitstepGrade? {
        val grades = allGrades()
        val index = grades.indexOf(grade)
        return grades.getOrNull(index - 1)
    }

    /**
     * 档位相邻关系：返回比指定档位厚一档的档位，特厚返回 null。
     */
    fun thickerNeighbor(grade: LastfitstepGrade): LastfitstepGrade? {
        val grades = allGrades()
        val index = grades.indexOf(grade)
        return grades.getOrNull(index + 1)
    }

    /**
     * 阶段工时占比：某阶段工时占五阶总工时的比重。
     * 为什么算占比：排产看瓶颈阶段，绝对工时受总量影响，占比更稳。
     */
    fun stageWorkloadShare(stage: LastfitstepStage, totalWorkload: Double): Double {
        if (totalWorkload <= 0.0) {
            return 0.0
        }
        val gradeHours = LastfitstepGrade.values().filter { it.anchorStage == stage }
        val stageHours = gradeHours.sumOf { it.workloadHours }
        return stageHours / totalWorkload
    }

    /** 阶段中文标签：供工艺单与进度条统一取文案。 */
    fun stageLabel(stage: LastfitstepStage): String = stage.label

    /** 档位落阶文案：“薄底档 → 纳鞋底”，供排产单备注。 */
    fun gradeAnchorText(grade: LastfitstepGrade): String =
        "${grade.label}档 → ${grade.anchorStage.label}"
}
