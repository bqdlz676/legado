package io.legado.app.core.host.strawknitstep

/**
 * 编缀分阶判定入口。
 * 为什么把五阶定义与边界归属收在 Host：边界口径写死在一处，Stats 与测试只引用结果；
 * 适用条件：密度为束/掌制非负实数，越界或非法数值返回错误码对象，全程不抛异常。
 * 五阶顺序：理草 → 打结 → 编片 → 缀合成衣 → 扎领带，对应蓑衣从原料到成衣的工序流。
 */
class StrawknitstepHost {

    // 第一道边界：8 束/掌，达到即由理草升入打结
    private val boundary1 = 8.0
    // 第二道边界：16 束/掌，达到即由打结升入编片
    private val boundary2 = 16.0
    // 第三道边界：24 束/掌，达到即由编片升入缀合成衣
    private val boundary3 = 24.0
    // 第四道边界：32 束/掌，达到即由缀合成衣升入扎领带收尾
    private val boundary4 = 32.0
    // 密度量程下限：0 束/掌为未编入状态
    private val minDensity = 0.0
    // 密度量程上限：64 束/掌已超手工编缀极限，再高视为录入错误
    private val maxDensity = 64.0

    /**
     * 分阶主入口。
     * 边界归属写死：恰等于边界值归入高阶（下界闭区间）。
     * 理由：边界密度即达到上一阶的起编标准，按"达标即升级"验收，
     * 避免卡在边界时两阶互相推诿；与低阶开区间配合，每道边界只有唯一归属，测试可逐点复核。
     */
    fun classify(density: Double): StrawknitstepModel {
        // 非法数值单列一档 204：NaN 与无穷不参与大小比较，先拦下来再谈量程
        if (!density.isFinite()) {
            return fallback(204, "密度含 NaN 或无穷大", density)
        }
        // 量程越界成档 201：负密度与超极限密度都不成立
        if (density < minDensity || density > maxDensity) {
            return fallback(201, "密度超出 0–64 束/掌", density)
        }

        val onBoundary = density == boundary1 || density == boundary2 ||
            density == boundary3 || density == boundary4

        // 落阶判定：when 自上而下短路，小于当前边界即留在本阶；
        // 边界值由下一支接住，实现"归高阶"的写死口径
        val stage = when {
            density < boundary1 -> Stage.organize()
            density < boundary2 -> Stage.knot()
            density < boundary3 -> Stage.weave()
            density < boundary4 -> Stage.assemble()
            else -> Stage.tie()
        }

        // 距下一阶的差距：最高阶返 0，其余用下一道边界减当前密度，先夹非负防止浮点回绕
        val gapToNext = when {
            stage.code == 5 -> 0.0
            stage.code == 1 -> boundary1 - density
            stage.code == 2 -> boundary2 - density
            stage.code == 3 -> boundary3 - density
            else -> boundary4 - density
        }.coerceAtLeast(0.0)

        return StrawknitstepModel(
            density = density,
            stageCode = stage.code,
            stageName = stage.name,
            onBoundary = onBoundary,
            lowerBound = stage.lower,
            upperBound = stage.upper,
            gapToNext = gapToNext,
            craftNote = stage.note,
            densityBand = stage.band,
            handoverCheck = stage.check,
            errorCode = 0,
            message = "分阶判定完成"
        )
    }

    // 四道边界只读出口：Stats 分布与测试边界断言取用，避免硬编码两组数
    fun boundaries(): List<Double> = listOf(boundary1, boundary2, boundary3, boundary4)

    // 边界归属口径说明：供注记与验收引用，文字与 classify 的 when 分支一一对应
    fun boundaryOwnershipNote(): String = "边界值归高阶（下界闭区间）：达标即升级，每道边界唯一归属"

    // 按阶号回查工序名：Stats 出报表时用，未知阶号返"未定阶"
    fun stageNameOf(code: Int): String = when (code) {
        1 -> "理草"
        2 -> "打结"
        3 -> "编片"
        4 -> "缀合成衣"
        5 -> "扎领带"
        else -> "未定阶"
    }

    // 单点边界判定：供上层快速问"这个密度是否卡在边界上"，不重建整条分阶链
    fun isBoundary(density: Double): Boolean {
        return density == boundary1 || density == boundary2 ||
            density == boundary3 || density == boundary4
    }

    // 下一阶阶号：最高阶返 0 表示已收尾；供工序排程看推进方向
    fun nextStageCode(code: Int): Int = when (code) {
        1 -> 2
        2 -> 3
        3 -> 4
        4 -> 5
        else -> 0
    }

    // 工序总阶数：五阶写死在此，Stats 算覆盖完整度时与本数对账
    fun stageTotalCount(): Int = 5

    // 密度量程端点：Stats 做边界审计时取上下限，不另抄一组常数
    fun densityRange(): Pair<Double, Double> = minDensity to maxDensity

    // 边界档位数：四道边界写死，与 boundaries() 对账，增减边界两处同改
    fun boundaryCount(): Int = 4

    // 兜底对象：非法密度时档位记 0，区间字段夹到量程端点，原始密度保留以便回放
    private fun fallback(code: Int, msg: String, density: Double): StrawknitstepModel {
        return StrawknitstepModel(
            density = density,
            stageCode = 0,
            stageName = "未定阶",
            onBoundary = false,
            lowerBound = minDensity,
            upperBound = maxDensity,
            gapToNext = 0.0,
            craftNote = "密度不成立，未进入工序判定",
            densityBand = "未定档",
            handoverCheck = "先修密度录入再谈工序交接",
            errorCode = code,
            message = msg
        )
    }

    // 工序档位内部定义：code/name/区间/注记/观感档/交接项集中一处，增减档位只改这里
    private data class Stage(
        val code: Int,
        val name: String,
        val lower: Double,
        val upper: Double,
        val note: String,
        val band: String,
        val check: String
    ) {
        companion object {
            // 阶 1 理草：原料整理，密度最低只做铺垫
            fun organize() = Stage(1, "理草", 0.0, 8.0, "分拣长短草茎、去穗去鞘，验收看草茎匀净", "疏", "草茎分拣到位后再打结")
            // 阶 2 打结：根部结头固定
            fun knot() = Stage(2, "打结", 8.0, 16.0, "草束根部打结固定，验收看结头紧实不滑脱", "较疏", "结头不滑后再编片")
            // 阶 3 编片：交错编成片身
            fun weave() = Stage(3, "编片", 16.0, 24.0, "逐束交错编成草片，验收看片身平整无疏隙", "适中", "片身平整后再缀合")
            // 阶 4 缀合成衣：片缝对齐缀到衣体
            fun assemble() = Stage(4, "缀合成衣", 24.0, 32.0, "草片按前后片缀合成衣，验收看片缝对齐", "密实", "衣体对齐后再扎领带")
            // 阶 5 扎领带：领口收尾
            fun tie() = Stage(5, "扎领带", 32.0, 64.0, "领口领带扎束收尾，验收看领口服帖", "密实", "成衣整领后交付")
        }
    }
}
