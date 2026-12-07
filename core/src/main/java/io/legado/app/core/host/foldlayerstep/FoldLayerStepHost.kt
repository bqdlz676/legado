package io.legado.app.core.host.foldlayerstep

/**
 * 叠剪分阶宿主：按折叠次数把工件判进五阶之一。
 * 区间口径为左闭右开 [下界, 上界)，边界值明确归高阶（达到边界即升入下一阶），
 * 理由写在 classify 注释里；非法入参返错误码对象，不抛异常。
 */
class FoldLayerStepHost {

    /** 校验入参：先排浮点 NaN，再排折叠次数越界；返回 StepCode.OK 表示可落阶。 */
    fun validate(input: FoldLayerStepInput): Int {
        // 参考厚度 NaN 单列编号：说明上游浮点缺失，与整数越界区分开。
        if (input.referenceThicknessMm.isNaN()) return StepCode.BAD_NAN
        // 负折叠次数没有工序意义；超过 MAX_FOLD 超出叠剪口径上限。
        if (input.foldCount < 0 || input.foldCount > StepSpec.MAX_FOLD) return StepCode.BAD_FOLD
        // 校验通过：进入区间判定。
        return StepCode.OK
    }

    /**
     * 区间落阶：四条边界依次比较。
     * 归属写死为左闭右开：折叠次数恰等于边界值时归入以该边界为下界的高阶。
     * 理由：达到边界折次即视为已完成上一阶的进阶动作，工序状态应反映当前实际进度；
     * 若把边界值归低阶，同一计数会在两阶之间悬置，台账无法确定工件当前落在哪一步。
     */
    private fun stageOf(foldCount: Int): CutStage {
        // 低于第一条边界：尚未对折，停在起稿阶。
        if (foldCount < StepSpec.BOUNDARY_ONE) return CutStage.DRAFT
        // [1,3)：已对折、未到粗剪门槛，处于折叠阶；折次 1 归本阶（高阶侧）。
        if (foldCount < StepSpec.BOUNDARY_TWO) return CutStage.FOLD
        // [3,5)：折次达到 3 即升入粗剪；折次 3 不归折叠阶。
        if (foldCount < StepSpec.BOUNDARY_THREE) return CutStage.ROUGH
        // [5,7)：折次达到 5 即升入细镂；折次 5 不归粗剪阶。
        if (foldCount < StepSpec.BOUNDARY_FOUR) return CutStage.FINE
        // 达到第四条边界及以上：折次 7 归揭离阶，不归细镂阶。
        return CutStage.RELEASE
    }

    /** 紧邻上边界：返回不超过折次的最大边界值；起稿段记 0，便于台账核对区间。 */
    private fun boundaryOf(foldCount: Int): Int {
        // 从高到低回落：先比对最高边界，命中即返回。
        if (foldCount >= StepSpec.BOUNDARY_FOUR) return StepSpec.BOUNDARY_FOUR
        if (foldCount >= StepSpec.BOUNDARY_THREE) return StepSpec.BOUNDARY_THREE
        if (foldCount >= StepSpec.BOUNDARY_TWO) return StepSpec.BOUNDARY_TWO
        if (foldCount >= StepSpec.BOUNDARY_ONE) return StepSpec.BOUNDARY_ONE
        // 起稿段没有可触及边界，记 0 哨兵。
        return 0
    }

    /** 主入口：校验通过则落阶，否则返回兜底结果；返回对象永远非 null。 */
    fun classify(input: FoldLayerStepInput): FoldLayerStepResult {
        // 先取校验码：失败分支直接组装兜底结果，不进区间比较。
        val code = validate(input)
        if (code != StepCode.OK) {
            // 失败时阶段回退起稿，备注注明是哪一类非法入参，避免误读成真实工序。
            return FoldLayerStepResult(
                ok = false,
                code = code,
                stage = CutStage.DRAFT,
                stageZh = CutStage.DRAFT.zh,
                nearestBoundary = 0,
                message = describe(code)
            )
        }
        // 合法折次：先定阶段，再取紧邻边界，一并留档。
        val stage = stageOf(input.foldCount)
        val boundary = boundaryOf(input.foldCount)
        // 成功说明固定带上区间口径，方便工艺注记复核边界归属。
        return FoldLayerStepResult(
            ok = true,
            code = StepCode.OK,
            stage = stage,
            stageZh = stage.zh,
            nearestBoundary = boundary,
            message = "折次 ${input.foldCount} 落 ${stage.zh} 阶；区间左闭右开，边界值归高阶"
        )
    }

    /** 便捷重载：只给折叠次数时按默认正厚度构造入参落阶；供测试与简单调用点使用。 */
    fun classifyByFold(foldCount: Int): FoldLayerStepResult {
        // 默认参考厚度 0.1 毫米，仅为避开 NaN 校验，不影响落阶结果。
        return classify(FoldLayerStepInput(foldCount, 0.1))
    }

    /** 四条边界只读出口：供 Stats 与外部核对分档口径，不允许在运行时改动。 */
    fun boundaries(): List<Int> {
        // 按折次轴从小到大排列；与 StepSpec 常量一一对应。
        return listOf(
            StepSpec.BOUNDARY_ONE,
            StepSpec.BOUNDARY_TWO,
            StepSpec.BOUNDARY_THREE,
            StepSpec.BOUNDARY_FOUR
        )
    }

    /** 批量落阶：逐条复用 classify，批次内单条失败不影响其他条目，顺序与入参一致。 */
    fun classifyBatch(inputs: List<FoldLayerStepInput>): List<FoldLayerStepResult> {
        // 空批次返空表；适用条件：尚未选入工件的空态台账。
        if (inputs.isEmpty()) return emptyList()
        // 逐条映射；Host 无跨条可变状态，批次结果与逐条连算等价。
        return inputs.map { classify(it) }
    }

    /** 按错误码给固定说明；文案随码走，保证同类非法入参注记口径一致。 */
    private fun describe(code: Int): String {
        return when (code) {
            StepCode.BAD_FOLD -> "折叠次数非法：需为 0 到 MAX_FOLD 的整数"
            StepCode.BAD_NAN -> "参考厚度为 NaN：浮点缺失，按非法入参兜底"
            else -> "未知分阶错误"
        }
    }

    /** 区间表出口：五段区间与四条边界一一对应，上界除末段外均为下一阶下界。 */
    fun intervals(): List<StageInterval> {
        // 按折次轴从小到大组装；揭离段上界取 MAX_FOLD 加一作哨兵，表示无上界。
        return listOf(
            StageInterval(0, StepSpec.BOUNDARY_ONE, CutStage.DRAFT),
            StageInterval(StepSpec.BOUNDARY_ONE, StepSpec.BOUNDARY_TWO, CutStage.FOLD),
            StageInterval(StepSpec.BOUNDARY_TWO, StepSpec.BOUNDARY_THREE, CutStage.ROUGH),
            StageInterval(StepSpec.BOUNDARY_THREE, StepSpec.BOUNDARY_FOUR, CutStage.FINE),
            StageInterval(StepSpec.BOUNDARY_FOUR, StepSpec.MAX_FOLD + 1, CutStage.RELEASE)
        )
    }

    /** 边界判定：折次恰好落在四条边界之一即为边界值；用于等值归属核对。 */
    fun isBoundary(foldCount: Int): Boolean {
        // 逐条边界比对；命中任一即返 true，否则 false。
        return boundaries().any { it == foldCount }
    }

    /** 阶段序出口：返回某阶段的阶序编号；供 Stats 做平均阶序与排序。 */
    fun stageCodeOf(stage: CutStage): Int {
        // 直接取枚举 code；枚举与阶段序一一对应，不存在越号。
        return stage.code
    }

    /** 阶段工艺注记：按阶段返回一句工序要点，供台账随落阶结果一并展示。 */
    fun stageNote(stage: CutStage): String {
        // 文案随枚举走，避免各调用点自撰口径不一。
        return when (stage) {
            CutStage.DRAFT -> "起稿：在纸面上描样定位，确定纹样骨架"
            CutStage.FOLD -> "折叠：按轴向对折叠齐，为下剪备层"
            CutStage.ROUGH -> "粗剪：沿轮廓剪去大块余纸，留足细镂余量"
            CutStage.FINE -> "细镂：在叠层上凿刻细纹，镂空留白"
            CutStage.RELEASE -> "揭离：掀开叠层，逐页整理成品与边角"
        }
    }

    /** 相邻边界：返回折次下方与上方最近的边界值；下界无边界记 0，上界无上界记哨兵。 */
    fun neighbors(foldCount: Int): Pair<Int, Int> {
        // 下方边界复用 boundaryOf；上方边界取第一条大于折次的边界，没有则返 MAX_FOLD+1。
        val lower = boundaryOf(foldCount)
        val upper = boundaries().firstOrNull { it > foldCount } ?: (StepSpec.MAX_FOLD + 1)
        return lower to upper
    }

    /** 落阶描述串：把阶段、边界与工序要点拼成一句注记；失败时返回兜底说明。 */
    fun describe(input: FoldLayerStepInput): String {
        // 先判校验码：失败直接走错误说明，不拼接工序要点。
        if (validate(input) != StepCode.OK) return describe(validate(input))
        // 合法：阶段要点加区间口径，便于直接写进工艺台账。
        val result = classify(input)
        return "${result.stageZh}：${stageNote(result.stage)}；紧邻边界 ${result.nearestBoundary}"
    }

    /** 批量带序号出口：返回下标与结果的配对，供上游按原位置回写台账。 */
    fun classifyIndexed(inputs: List<FoldLayerStepInput>): List<Pair<Int, FoldLayerStepResult>> {
        // 空批次返空表；逐条挂原下标，避免批次顺序丢失。
        if (inputs.isEmpty()) return emptyList()
        return inputs.mapIndexed { index, input -> index to classify(input) }
    }

    /** 合法折次窗口出口：返回 0 到 MAX_FOLD 的闭区间；供外部做录入前的前置裁剪。 */
    fun foldCountWindow(): IntRange {
        // 区间两端与 StepSpec 常量对齐；越界折次在 validate 中已单独编号。
        return 0..StepSpec.MAX_FOLD
    }

    /** 边界集合出口：四条边界去重为集合；供等值归属判定做快速包含判断。 */
    fun boundarySet(): Set<Int> {
        // 由 boundaries 转集合；边界值集合在运行期不允许增删。
        return boundaries().toSet()
    }

    /** 幂等入口：同一入参连判两次，阶段与边界逐字段一致。 */
    fun classifyTwice(input: FoldLayerStepInput): Pair<FoldLayerStepResult, FoldLayerStepResult> {
        // 第一次与第二次各算一遍；无缓存无随机，结果同源同值。
        val first = classify(input)
        val second = classify(input)
        return first to second
    }
}
