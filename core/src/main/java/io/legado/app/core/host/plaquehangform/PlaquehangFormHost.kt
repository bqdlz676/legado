package io.legado.app.core.host.plaquehangform

import kotlin.math.min

/**
 * 匾面形制计算主机：输入匾长、匾高、字数，输出字间距、单字可用框与需金箔面积。
 * 口径约定：越界一律返回带错误码的确定对象，不抛异常；所有除法先判分母，禁止除零。
 *
 * 收口取舍：有限性检查先于几何计算，NaN / 无穷在乘除之前拦截；长与高的下限、上限按闭区间等号归属，贴线合法、越界才打码；字数为正整数，零字归空态兜底不在本件出框；单字缝隙为零，多字缝隙数比字数少一，先判分母禁除零；内幅为正才布字，留白反超尺寸按非法收口；字框取宽高较小值保证字形不拉长压扁；非法条目几何回零、错误码与说明留痕，不抛异常。
 */
class PlaquehangFormHost {

    /**
     * 解析一条匾面形制。
     * @param length 匾长（厘米）
     * @param height 匾高（厘米）
     * @param charCount 匾面字数
     * @return 形制注记；非法入参几何字段回零，错误码见 [PlaquehangFormSpec]。
     */
    fun analyze(length: Double, height: Double, charCount: Int): PlaquehangFormModel {
        // 先做有限性检查：NaN 与无穷值进入乘除会污染整条注记，必须在几何计算之前拦截。
        if (!length.isFinite() || !height.isFinite()) {
            return PlaquehangFormModel.invalid(length, height, charCount,
                PlaquehangFormSpec.CODE_NON_FINITE, "匾长或匾高不是有限数值，无法排字")
        }
        // 长度方向：非正或低于下限都视为料不足匾；下限判断在此一并收口，避免下游重复校验。
        if (length <= 0.0 || length < PlaquehangFormSpec.MIN_LENGTH) {
            return PlaquehangFormModel.invalid(length, height, charCount,
                PlaquehangFormSpec.CODE_LENGTH_INVALID, "匾长非正或低于成匾下限")
        }
        // 高度方向同理；竖向尺寸决定单字框高，非法时不能给出任何框高。
        if (height <= 0.0 || height < PlaquehangFormSpec.MIN_HEIGHT) {
            return PlaquehangFormModel.invalid(length, height, charCount,
                PlaquehangFormSpec.CODE_HEIGHT_INVALID, "匾高非正或低于成匾下限")
        }
        // 字数必须为正整数；零字匾属于空态兜底范畴，不在本形制计算内出框。
        if (charCount <= 0) {
            return PlaquehangFormModel.invalid(length, height, charCount,
                PlaquehangFormSpec.CODE_CHAR_COUNT_INVALID, "匾面字数为零或为负")
        }
        // 极巨形制单独打码：尺寸过大虽数学可算，但超出传统匾额可制作范围，需退回改尺。
        if (length > PlaquehangFormSpec.MAX_LENGTH) {
            return PlaquehangFormModel.invalid(length, height, charCount,
                PlaquehangFormSpec.CODE_OVERSIZE, "匾长超出传统匾额可制作上限")
        }

        // 左右耳留白：按长向比例均分两侧，剩余宽度才进入布字内幅。
        val sideMargin = length * PlaquehangFormSpec.SIDE_MARGIN_RATIO
        // 天地头留白：按高向比例均分上下，压住字形不飘边。
        val topMargin = height * PlaquehangFormSpec.TOP_MARGIN_RATIO
        // 内宽：扣除两侧耳留白；内高：扣除上下天地头。
        val innerWidth = length - sideMargin * 2.0
        val innerHeight = height - topMargin * 2.0
        // 内幅必须为正：若留白比例反超尺寸（极微匾），按非法高度收口，不给负内幅。
        if (innerWidth <= 0.0 || innerHeight <= 0.0) {
            return PlaquehangFormModel.invalid(length, height, charCount,
                PlaquehangFormSpec.CODE_HEIGHT_INVALID, "留白后内幅为非正值，无法布字")
        }

        // 字间通气总量：先从内宽整体划出缝隙份额，再均分到相邻字之间。
        val totalGap = innerWidth * PlaquehangFormSpec.GAP_TOTAL_RATIO
        // 单字无邻字，缝隙为零；多字时缝隙数比字数少一，此处先判分母避免除零。
        val charGap = if (charCount > 1) totalGap / (charCount - 1) else 0.0
        // 单字可用宽：内宽扣掉全部缝隙后均分；字数已校验为正，分母安全。
        val boxWidth = (innerWidth - totalGap) / charCount
        // 单字可用高：即内高，匾额通常单行布字，框高受内幅竖向约束。
        val boxHeight = innerHeight
        // 取宽高较小值作方框边长：匾额字形近方，方框优先保证不横向拉扁。
        val charBox = min(boxWidth, boxHeight).coerceAtLeast(0.0)
        // 金箔面积：整个内幅素面都要打底髹金，再乘贴金搭边折损系数。
        val goldArea = innerWidth * innerHeight * PlaquehangFormSpec.LEAF_LOSS_FACTOR
        // 布字利用率：字面方框总面积占内幅比例；内幅已判为正，分母安全。
        val utilization = if (innerWidth * innerHeight > 0.0) {
            (charCount * charBox * charBox) / (innerWidth * innerHeight)
        } else {
            0.0
        }

        return PlaquehangFormModel(
            length = length,
            height = height,
            charCount = charCount,
            sideMargin = sideMargin,
            topMargin = topMargin,
            innerWidth = innerWidth,
            innerHeight = innerHeight,
            charGap = charGap,
            charBox = charBox,
            goldArea = goldArea,
            utilization = utilization,
            errorCode = PlaquehangFormSpec.CODE_OK,
            message = "形制合法：可布 $charCount 字，单字框边长约 $charBox 厘米"
        )
    }

    /**
     * 批量解析：逐条独立计算，单条非法不影响其余条目；空列表直接返回空表。
     * 适用条件：一批匾额形制同时注记，需要逐条保留错误码供下游筛选。
     */
    fun batchAnalyze(rows: List<Triple<Double, Double, Int>>): List<PlaquehangFormModel> {
        // 空列表短路返回，避免在循环里做无意义的空转。
        if (rows.isEmpty()) return emptyList()
        // 逐条映射：每条调用同一套校验口径，保证批量与单条结果完全一致。
        return rows.map { row -> analyze(row.first, row.second, row.third) }
    }

    /**
     * 取两条形制中布字更宽松的一条（按单字框边长比较）。
     * 非法条目的框边长为 0，自然排在合法条目之后，无需额外判空。
     */
    fun pickRoomier(left: PlaquehangFormModel, right: PlaquehangFormModel): PlaquehangFormModel {
        return if (left.charBox >= right.charBox) left else right
    }

    /** 字框宽高比：比值接近 1 见方，偏大偏扁都说明字形会被拉变形。 */
    fun layoutRatio(model: PlaquehangFormModel): Double {
        // 框高为零时比例无意义，回零避免除零。
        if (model.innerHeight <= 0.0) return 0.0
        return model.charBox / model.innerHeight
    }

    /** 内幅空余占比：一减利用率，供排样判断是否还有加宽字形的余地。 */
    fun headroom(model: PlaquehangFormModel): Double {
        return (1.0 - model.utilization).coerceIn(0.0, 1.0)
    }

    /** 按利用率判松紧：低半为松，半到八成为适中，八成以上为紧。 */
    fun tightness(model: PlaquehangFormModel): Tightness {
        return when {
            model.utilization < 0.5 -> Tightness.LOOSE
            model.utilization < 0.8 -> Tightness.FIT
            else -> Tightness.TIGHT
        }
    }

    /**
     * 多行布字规划：按每行字数上限把整匾拆成若干行。
     * 适用条件：字数较多需分行的匾；单行匾也返回一行规划，口径统一。
     */
    fun planRows(model: PlaquehangFormModel, charsPerRow: Int): List<RowPlan> {
        // 每行上限非正或条目非法，返回空规划，不编造行信息。
        if (charsPerRow <= 0 || !model.isValid) return emptyList()
        val plans = mutableListOf<RowPlan>()
        var remaining = model.charCount
        var row = 1
        // 逐行填满：每行取上限与剩余字数的较小值，直到分完。
        while (remaining > 0) {
            val take = minOf(charsPerRow, remaining)
            plans.add(RowPlan(rowIndex = row, charCount = take, rowWidth = model.innerWidth))
            remaining -= take
            row += 1
        }
        return plans
    }

    /** 一批形制中的最小字间距：反映最挤一块匾的透气程度。 */
    fun smallestGap(rows: List<PlaquehangFormModel>): Double {
        // 空列表回零；非空取最小值，非法条目间距为零自然入选。
        if (rows.isEmpty()) return 0.0
        return rows.minOf { it.charGap }
    }

    /** 比较两条形制的框边长：左侧更宽返回真，供排序与筛选复用。 */
    fun widerBox(left: PlaquehangFormModel, right: PlaquehangFormModel): Boolean {
        return left.charBox > right.charBox
    }

    /** 分行数：复用行规划结果的行数，避免两套分行口径不一致。 */
    fun rowCount(model: PlaquehangFormModel, charsPerRow: Int): Int {
        return planRows(model, charsPerRow).size
    }

    /** 一批形制的平均字间距：合法条目间距的中枢，供备料排样参考。 */
    fun averageGap(rows: List<PlaquehangFormModel>): Double {
        val valid = rows.filter { it.isValid }
        if (valid.isEmpty()) return 0.0
        return valid.map { it.charGap }.average()
    }

    /** 内幅余量：内宽减内高的差值，反映匾身横纵舒展程度。 */
    fun innerHeadroom(model: PlaquehangFormModel): Double {
        return (model.innerWidth - model.innerHeight).coerceAtLeast(0.0)
    }
}
