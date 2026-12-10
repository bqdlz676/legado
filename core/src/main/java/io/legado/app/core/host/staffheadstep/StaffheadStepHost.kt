package io.legado.app.core.host.staffheadstep

/**
 * 装柄分阶 Host：校验杖径 → 按四条边界落阶 → 返回工序描述与工艺参数。
 * 判定采用逐级向下比较：d ≤ 边界1 落一阶，否则 d ≤ 边界2 落二阶，依此类推；
 * 边界值因此自然归入低阶，与 Model 中写死的归属规则一致。
 */
object StaffheadStepHost {

    /** 五道工序台账：区间下界开放注明，上界按低阶归属闭合在本阶；
     *  削量、工具、复检要点随阶给出，工艺注记可直接引用，不必另查工艺卡。 */
    private val stages: List<StaffheadStepStage> = listOf(
        StaffheadStepStage(
            index = 1,
            name = "选材",
            lowerMm = 0.0,
            upperMm = StaffheadStepLimits.BOUNDARY_1_MM,
            allowanceMm = 0.0,
            standardMinutes = 5.0,
            tool = "卡尺、含水率测针",
            inspection = "直纹无虫蛀，含水率达标，端面无开裂。",
            action = "验材性、挑直纹料，剔除虫蛀开裂段，定毛坯长度。"
        ),
        StaffheadStepStage(
            index = 2,
            name = "校直",
            lowerMm = StaffheadStepLimits.BOUNDARY_1_MM,
            upperMm = StaffheadStepLimits.BOUNDARY_2_MM,
            allowanceMm = 1.0,
            standardMinutes = 15.0,
            tool = "校直架、火把或压重",
            inspection = "沿杖身目视无弯弧，平台滚动无跳动。",
            action = "上火烤校或重压调直，弯曲点逐段复检，直度达标再转下道。"
        ),
        StaffheadStepStage(
            index = 3,
            name = "削杖头",
            lowerMm = StaffheadStepLimits.BOUNDARY_2_MM,
            upperMm = StaffheadStepLimits.BOUNDARY_3_MM,
            allowanceMm = 2.0,
            standardMinutes = 20.0,
            tool = "刨刀、刮刀",
            inspection = "握持段圆顺，留足装柄余量，端面修平。",
            action = "粗削杖头握持段，留出装柄余量，端面修平。"
        ),
        StaffheadStepStage(
            index = 4,
            name = "装柄",
            lowerMm = StaffheadStepLimits.BOUNDARY_3_MM,
            upperMm = StaffheadStepLimits.BOUNDARY_4_MM,
            allowanceMm = 1.5,
            standardMinutes = 25.0,
            tool = "柄料、缠线、粘合夹具",
            inspection = "柄身与杖身同心，握持直径合手，粘接无松动。",
            action = "套柄或缠柄，校核握持直径与握感，柄身与杖身同心。"
        ),
        StaffheadStepStage(
            index = 5,
            name = "包铜箍",
            lowerMm = StaffheadStepLimits.BOUNDARY_4_MM,
            upperMm = StaffheadStepLimits.MAX_DIAMETER_MM,
            allowanceMm = 1.0,
            standardMinutes = 18.0,
            tool = "铜皮、敲箍锤、锉刀",
            inspection = "箍口敲实无缝隙，收口打磨不刮手，杖头防劈裂。",
            action = "粗径杖头包铜箍加固，箍口敲实，防劈裂并收口打磨。"
        )
    )

    /** 四条边界台账：valueMm 归低阶；upperStage 为越过边界后进入的高阶。 */
    val boundaries: List<StaffheadBoundary> = listOf(
        StaffheadBoundary(StaffheadStepLimits.BOUNDARY_1_MM, 1, 2, "12 mm 归选材阶"),
        StaffheadBoundary(StaffheadStepLimits.BOUNDARY_2_MM, 2, 3, "18 mm 归校直阶"),
        StaffheadBoundary(StaffheadStepLimits.BOUNDARY_3_MM, 3, 4, "24 mm 归削杖头阶"),
        StaffheadBoundary(StaffheadStepLimits.BOUNDARY_4_MM, 4, 5, "32 mm 归装柄阶")
    )

    /** 对外暴露工序台账，供排产注记读取各阶标准工时、削量与主用工具。 */
    fun stageCatalog(): List<StaffheadStepStage> = stages

    /** 对外暴露边界台账，供工艺卡绘制分阶刻度与边界归属说明。 */
    fun boundaryList(): List<StaffheadBoundary> = boundaries

    /** 工序总数：固定五阶，供排产表校验阶号范围。 */
    fun stageCount(): Int = stages.size

    /** 入参校验：先拦 NaN，再拦非正数，最后拦越界；NaN 比较大小会失真，必须最先判。 */
    private fun validate(diameterMm: Double): String? {
        if (diameterMm.isNaN()) return StaffheadStepCodes.ERR_NAN
        if (diameterMm <= 0.0) return StaffheadStepCodes.ERR_NON_POSITIVE
        if (diameterMm < StaffheadStepLimits.MIN_DIAMETER_MM ||
            diameterMm > StaffheadStepLimits.MAX_DIAMETER_MM
        ) {
            return StaffheadStepCodes.ERR_OUT_OF_RANGE
        }
        return null
    }

    /** 落阶主入口：失败路径阶号回 0、工艺字段回空，不抛异常。 */
    fun classify(input: StaffheadStepInput): StaffheadStepResult {
        val badCode = validate(input.diameterMm)
        if (badCode != null) {
            return StaffheadStepResult(
                code = badCode,
                stageIndex = 0,
                stageName = "",
                diameterMm = 0.0,
                lowerMm = 0.0,
                upperMm = 0.0,
                allowanceMm = 0.0,
                standardMinutes = 0.0,
                tool = "",
                inspection = "",
                action = "",
                message = explain(badCode)
            )
        }
        val d = input.diameterMm
        val stage = when {
            d <= StaffheadStepLimits.BOUNDARY_1_MM -> stages[0]
            d <= StaffheadStepLimits.BOUNDARY_2_MM -> stages[1]
            d <= StaffheadStepLimits.BOUNDARY_3_MM -> stages[2]
            d <= StaffheadStepLimits.BOUNDARY_4_MM -> stages[3]
            else -> stages[4]
        }
        return StaffheadStepResult(
            code = StaffheadStepCodes.OK,
            stageIndex = stage.index,
            stageName = stage.name,
            diameterMm = d,
            lowerMm = stage.lowerMm,
            upperMm = stage.upperMm,
            allowanceMm = stage.allowanceMm,
            standardMinutes = stage.standardMinutes,
            tool = stage.tool,
            inspection = stage.inspection,
            action = stage.action,
            message = "杖径 ${trim(d)} mm 落${stage.name}阶；边界值归低阶，卡尺贴边按细径复检。"
        )
    }

    /** 取下一阶阶号：末阶返回 0 表示已到线尾，便于排产顺序推进判断。 */
    fun nextStage(stageIndex: Int): Int {
        if (stageIndex < 1 || stageIndex >= stages.size) return 0
        return stageIndex + 1
    }

    /** 取上一阶阶号：首阶返回 0 表示已到料首，回退工序据此判断。 */
    fun previousStage(stageIndex: Int): Int {
        if (stageIndex <= 1 || stageIndex > stages.size) return 0
        return stageIndex - 1
    }

    /** 文案里只带一位小数，避免长浮点污染工艺注记。 */
    private fun trim(d: Double): String = String.format("%.1f", d)

    private fun explain(code: String): String = when (code) {
        StaffheadStepCodes.ERR_NAN -> "杖径为 NaN，量具读数缺失，需重新测量后再落阶。"
        StaffheadStepCodes.ERR_NON_POSITIVE -> "杖径非正，截面不存在，不能进入装柄工序。"
        StaffheadStepCodes.ERR_OUT_OF_RANGE -> "杖径超出手杖装柄线区间，需改走柱料或细作线。"
        else -> "未知错误。"
    }
}
