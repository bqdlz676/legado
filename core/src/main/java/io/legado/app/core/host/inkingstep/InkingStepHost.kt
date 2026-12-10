package io.legado.app.core.host.inkingstep

/**
 * 刷印阶段宿主：纯数值落阶，不读写外部状态。
 * 边界归属写死为「下界含、上界不含」即恰在边界值归高阶：达到边界即满足下一作业档的
 * 物理条件（墨量已浸润/压力已到位），归高阶可提前调度下一步人手；左闭右开也保证同一
 * 读数只命中一档，判定为纯函数，同输入必落同阶，便于台账复算。
 */
object InkingStepHost {

    /** 墨量边界：干墨 <20，薄墨 [20,40)，匀墨 [40,70)，饱墨 ≥70。 */
    private const val INK_THIN = 20.0
    private const val INK_EVEN = 40.0
    private const val INK_RICH = 70.0

    /** 压力边界：轻压 <25，匀压 [25,50)，重压 [50,75)，极重压 ≥75。 */
    private const val PRESS_MEDIUM = 25.0
    private const val PRESS_HEAVY = 50.0
    private const val PRESS_EXTREME = 75.0

    /** 晾干阶近零压上限：低于该压力视为已卸压晾纸，与轻压档（<25）再切一刀。 */
    private const val DRYING_PRESSURE = 10.0

    /** 主入口：对单次采样落阶；非法读数返回错误码结果，绝不抛异常。 */
    fun classify(sample: InkingStepSample): InkingStepResult {
        val code = validate(sample.ink, sample.pressure)
        if (code != InkingStepCode.OK) {
            return invalid(code, sample.ink, sample.pressure)
        }
        return decide(sample.ink, sample.pressure)
    }

    /** 便捷重载：逐项传参，口径与采样对象入口一致。 */
    fun classify(ink: Double, pressure: Double): InkingStepResult {
        return classify(InkingStepSample(ink, pressure))
    }

    /** 批量落阶：逐条独立判定，供工位普查序列使用。 */
    fun classifyAll(samples: List<InkingStepSample>): List<InkingStepResult> {
        return samples.map { classify(it) }
    }

    /** 工序相邻：阶段序号差 1 视为相邻；跨两阶以上属跳阶，排产时需复核是否漏工序。 */
    fun adjacent(a: PrintStage, b: PrintStage): Boolean {
        return kotlin.math.abs(a.code - b.code) == 1
    }

    /** 衔接序列：逐对比较相邻采样，记录是否相邻、是否按工序号递增，不修改原采样。 */
    fun trace(samples: List<InkingStepSample>): List<StageTransition> {
        val results = samples.map { classify(it) }
        val transitions = mutableListOf<StageTransition>()
        for (index in 1 until results.size) {
            val from = results[index - 1].stage
            val to = results[index].stage
            transitions.add(StageTransition(from, to, adjacent(from, to), to.code > from.code))
        }
        return transitions
    }

    /** 边界口径说明：把四档边界值与归属规则汇成一段，回执与看板可直接引用。 */
    fun boundaryReport(): String {
        return "墨量边界 ${INK_THIN.toInt()}/${INK_EVEN.toInt()}/${INK_RICH.toInt()}，压力边界 ${PRESS_MEDIUM.toInt()}/${PRESS_HEAVY.toInt()}/${PRESS_EXTREME.toInt()}；边界归高阶（下界含、上界不含）"
    }

    /** 工序顺序表：按 code 升序返回五阶，供排产甘特与工序对照，顺序不随枚举声明漂移。 */
    fun orderedStages(): List<PrintStage> {
        return PrintStage.values().sortedBy { it.code }
    }

    /** 是否处于刷印主作业：墨足且施压，与落阶规则里的 BRUSHING 条件同源，避免两处口径分叉。 */
    fun needsBrushwork(ink: Double, pressure: Double): Boolean {
        val inkT = inkTier(ink)
        val pressT = pressureTier(pressure)
        val inkReady = inkT == InkTier.EVEN || inkT == InkTier.RICH
        val pressReady = pressT == PressureTier.MEDIUM ||
            pressT == PressureTier.HEAVY ||
            pressT == PressureTier.EXTREME
        return inkReady && pressReady
    }

    /** 衔接报告：汇总相邻阶次中跳阶与倒序的条数，供车间复核工序流是否顺次。 */
    fun transitionReport(transitions: List<StageTransition>): String {
        val jumps = transitions.count { !it.adjacent }
        val reversed = transitions.count { !it.ordered }
        return "衔接 ${transitions.size} 段，跳阶 $jumps 段，倒序 $reversed 段"
    }

    /** 校验：墨量先于压力检查；NaN、无穷与负值均判非法，不参与档位比较。 */
    private fun validate(ink: Double, pressure: Double): Int {
        if (!ink.isFinite() || ink < 0.0) {
            return InkingStepCode.BAD_INK
        }
        if (!pressure.isFinite() || pressure < 0.0) {
            return InkingStepCode.BAD_PRESSURE
        }
        return InkingStepCode.OK
    }

    /** 墨量分档：比较一律「小于边界才留低档」，等于边界升入高阶，归属见类注释。 */
    private fun inkTier(ink: Double): InkTier {
        return when {
            ink < INK_THIN -> InkTier.DRY
            ink < INK_EVEN -> InkTier.THIN
            ink < INK_RICH -> InkTier.EVEN
            else -> InkTier.RICH
        }
    }

    /** 压力分档：同墨量口径，左闭右开，边界值归高阶。 */
    private fun pressureTier(pressure: Double): PressureTier {
        return when {
            pressure < PRESS_MEDIUM -> PressureTier.LIGHT
            pressure < PRESS_HEAVY -> PressureTier.MEDIUM
            pressure < PRESS_EXTREME -> PressureTier.HEAVY
            else -> PressureTier.EXTREME
        }
    }

    /** 落阶规则：按工序物理条件从强到弱排序，先命中先归属，避免规则互相覆盖。 */
    private fun decide(ink: Double, pressure: Double): InkingStepResult {
        val inkT = inkTier(ink)
        val pressT = pressureTier(pressure)
        val richOrEven = inkT == InkTier.RICH || inkT == InkTier.EVEN
        val mediumUp = pressT == PressureTier.MEDIUM ||
            pressT == PressureTier.HEAVY ||
            pressT == PressureTier.EXTREME

        val stage = when {
            // 刷印：墨足且施压，是压力与墨量同时到位的主作业阶。
            richOrEven && mediumUp -> PrintStage.BRUSHING
            // 晾干：近零压且墨已干或转薄，纸已离版上架。
            pressure < DRYING_PRESSURE && (inkT == InkTier.DRY || inkT == InkTier.THIN) -> PrintStage.DRYING
            // 揭纸：轻压卸力，墨仍饱或刚转薄，对应起纸动作。
            pressT == PressureTier.LIGHT && (inkT == InkTier.RICH || inkT == InkTier.THIN) -> PrintStage.PEELING
            // 覆纸：轻压铺平，墨薄而匀，尚未施压刷背。
            pressT == PressureTier.LIGHT && (inkT == InkTier.THIN || inkT == InkTier.EVEN) -> PrintStage.COVERING
            // 上墨：干墨状态，版片待上墨或刚上墨。
            inkT == InkTier.DRY -> PrintStage.INKING
            // 兜底：未命中显式规则时归上墨阶并在 reason 标注，不悬空、不抛异常。
            else -> PrintStage.INKING
        }
        val reason = reasonFor(stage, inkT, pressT)
        return InkingStepResult(stage, inkT, pressT, InkingStepCode.OK, reason)
    }

    /** 为命中阶段补一句可读判定依据，便于回执与工位看板展示。 */
    private fun reasonFor(stage: PrintStage, inkT: InkTier, pressT: PressureTier): String {
        return when (stage) {
            PrintStage.BRUSHING -> "墨量${inkT.label}且压力${pressT.label}，落入刷印阶"
            PrintStage.DRYING -> "近零压且墨${inkT.label}，落入晾干阶"
            PrintStage.PEELING -> "轻压卸力且墨${inkT.label}，落入揭纸阶"
            PrintStage.COVERING -> "轻压铺纸且墨${inkT.label}，落入覆纸阶"
            PrintStage.INKING -> "墨${inkT.label}压力${pressT.label}，归入上墨阶"
        }
    }

    /** 非法分支：档位取兜底枚举，reason 说明非法项；返回值仍为确定对象。 */
    private fun invalid(code: Int, ink: Double, pressure: Double): InkingStepResult {
        val reason = if (code == InkingStepCode.BAD_INK) {
            "墨量非法（NaN/无穷/负值）：$ink"
        } else {
            "压力非法（NaN/无穷/负值）：$pressure"
        }
        return InkingStepResult(
            stage = PrintStage.INKING,
            inkTier = InkTier.DRY,
            pressureTier = PressureTier.LIGHT,
            errorCode = code,
            reason = reason
        )
    }
}
