package io.legado.app.core.host.roadsidepavilionform

import kotlin.math.floor

/**
 * 路亭形制测算宿主：把面阔、进深、檐高三项实测换算成待客数、遮雨面积、通风比。
 * 设计口径：越界与非数值一律返回带错误码的确定模型，不在测算路径上抛异常，
 * 适用条件：输入均为 Double，NaN/无穷/非正/超上限由错误码区分，调用方按 errorCode 分流。
 */
class RoadsidePavilionFormHost {

    /** 测算主入口：三项尺寸依次校验，先拦数值无效，再拦各尺寸工程区间。 */
    fun compute(
        width: Double,
        depth: Double,
        eaveHeight: Double
    ): RoadsidePavilionFormModel {
        // 先做数值有效性判断：NaN 与无穷参与乘除会传染成垃圾结果，必须最先剔除
        if (isNonNumeric(width) || isNonNumeric(depth) || isNonNumeric(eaveHeight)) {
            return RoadsidePavilionFormModel.invalid(
                width, depth, eaveHeight,
                RoadsidePavilionFormModel.ERROR_NUMERIC,
                "含 NaN 或无穷值，无法测算"
            )
        }
        // 面阔单独判：亭正面宽度必须为正且不超上限，否则遮雨投影方向不成立
        if (!inOpenRange(width, RoadsidePavilionFormModel.MAX_WIDTH)) {
            return RoadsidePavilionFormModel.invalid(
                width, depth, eaveHeight,
                RoadsidePavilionFormModel.ERROR_WIDTH,
                "面阔越界：应在 (0, ${RoadsidePavilionFormModel.MAX_WIDTH}] 米"
            )
        }
        // 进深单独判：与面阔同区间但错误码独立，便于图鉴侧定位是哪一厢量错
        if (!inOpenRange(depth, RoadsidePavilionFormModel.MAX_DEPTH)) {
            return RoadsidePavilionFormModel.invalid(
                width, depth, eaveHeight,
                RoadsidePavilionFormModel.ERROR_DEPTH,
                "进深越界：应在 (0, ${RoadsidePavilionFormModel.MAX_DEPTH}] 米"
            )
        }
        // 檐高单独判：净空必须为正，超高亭按记录错误处理而不是折算压缩
        if (!inOpenRange(eaveHeight, RoadsidePavilionFormModel.MAX_HEIGHT)) {
            return RoadsidePavilionFormModel.invalid(
                width, depth, eaveHeight,
                RoadsidePavilionFormModel.ERROR_HEIGHT,
                "檐高越界：应在 (0, ${RoadsidePavilionFormModel.MAX_HEIGHT}] 米"
            )
        }
        // 遮雨面积取水平投影：路亭檐口出檐未单列，故按柱网围合的面阔乘进深估算
        val rainArea = width * depth
        // 待客数按人均占地向下取整：暂歇不排满，余数不足一人不进位，避免虚报容量
        val rawGuests = floor(rainArea / RoadsidePavilionFormModel.AREA_PER_GUEST).toInt()
        val guests = if (rawGuests < 0) 0 else rawGuests
        // 通风比＝四面开敞立面面积／亭面面积：两向立面各两面，立面高取檐高
        val ventilationRatio = 2.0 * eaveHeight * (width + depth) / rainArea
        return RoadsidePavilionFormModel(
            width = width,
            depth = depth,
            eaveHeight = eaveHeight,
            guests = guests,
            rainArea = rainArea,
            ventilationRatio = ventilationRatio,
            errorCode = RoadsidePavilionFormModel.ERROR_OK,
            message = "形制有效"
        )
    }

    /**
     * 安全包装：理论上 compute 已不抛异常，此入口再兜一层算术溢出与未知错误，
     * 适用条件：供上层批量扫描旧数据使用，任何意外都落成错误码 4 的占位模型。
     */
    fun computeSafe(width: Double, depth: Double, eaveHeight: Double): RoadsidePavilionFormModel {
        return try {
            compute(width, depth, eaveHeight)
        } catch (t: Throwable) {
            RoadsidePavilionFormModel.invalid(
                width, depth, eaveHeight,
                RoadsidePavilionFormModel.ERROR_NUMERIC,
                "测算异常已兜底：${t.javaClass.simpleName}"
            )
        }
    }

    /** 数值无效判定：NaN 与正负无穷都不能进入四则运算，单独成方法便于测试直引。 */
    fun isNonNumeric(value: Double): Boolean = value.isNaN() || value.isInfinite()

    /** 开区间校验：(0, upper]，上界含、下界不含；零与负值视为未量到。 */
    fun inOpenRange(value: Double, upper: Double): Boolean = value > 0.0 && value <= upper

    /** 单参面阔校验：供表单侧逐项失焦提示使用，返回越界原因文案。 */
    fun checkWidth(width: Double): String = when {
        isNonNumeric(width) -> "面阔非数值"
        !inOpenRange(width, RoadsidePavilionFormModel.MAX_WIDTH) -> "面阔越界"
        else -> ""
    }

    /** 单参进深校验：口径同面阔，错误提示独立成条。 */
    fun checkDepth(depth: Double): String = when {
        isNonNumeric(depth) -> "进深非数值"
        !inOpenRange(depth, RoadsidePavilionFormModel.MAX_DEPTH) -> "进深越界"
        else -> ""
    }

    /** 单参檐高校验：口径同上，净空不足单独提示。 */
    fun checkHeight(eaveHeight: Double): String = when {
        isNonNumeric(eaveHeight) -> "檐高非数值"
        !inOpenRange(eaveHeight, RoadsidePavilionFormModel.MAX_HEIGHT) -> "檐高越界"
        else -> ""
    }

    /** 形制描述串：有效模型报三项注记，无效模型报错误码，供列表侧一行展示。 */
    fun describe(model: RoadsidePavilionFormModel): String = if (model.isValid()) {
        "客 ${model.guests} 人 · 遮雨 ${formatArea(model.rainArea)} · 通风 ${formatRatio(model.ventilationRatio)}"
    } else {
        "无效（码 ${model.errorCode}）：${model.message}"
    }

    /** 人均占地：遮雨面积除以待客数；无客或无效模型记 0.0，避免除零。 */
    fun densityPerGuest(model: RoadsidePavilionFormModel): Double {
        if (!model.isValid() || model.guests <= 0) return 0.0
        return model.rainArea / model.guests
    }

    /** 通风档位：比值低于闭塞线记闭塞，两线之间记适中，高于通透线记通透。 */
    fun ratioBand(ratio: Double): String = when {
        !ratio.isFinite() || ratio <= 0.0 -> "未知"
        ratio < RATIO_BAND_LOW -> "闭塞"
        ratio <= RATIO_BAND_HIGH -> "适中"
        else -> "通透"
    }

    /** 待客档位：不足小亭线记小亭，两线之间记中亭，超过大亭线记大亭。 */
    fun capacityGrade(guests: Int): String = when {
        guests <= 0 -> "未计"
        guests < CAPACITY_MID -> "小亭"
        guests <= CAPACITY_HIGH -> "中亭"
        else -> "大亭"
    }

    /** 遮雨档位：沿用面积归档口径，把低中高换成卡片可读的遮雨分级。 */
    fun shelterGrade(area: Double): String = when (RoadsidePavilionFormStats.bandOf(area)) {
        "低" -> "小遮雨"
        "中" -> "中遮雨"
        "高" -> "大遮雨"
        else -> "未知"
    }

    /** 单模型问题清单：有效模型返空表，无效模型按错误码给一条可读原因。 */
    fun issuesOf(model: RoadsidePavilionFormModel): List<String> = when (model.errorCode) {
        RoadsidePavilionFormModel.ERROR_OK -> emptyList()
        RoadsidePavilionFormModel.ERROR_WIDTH -> listOf("面阔越界")
        RoadsidePavilionFormModel.ERROR_DEPTH -> listOf("进深越界")
        RoadsidePavilionFormModel.ERROR_HEIGHT -> listOf("檐高越界")
        else -> listOf("数值无效")
    }

    /** 批量问题汇总：逐条收集待修项，供旧数据扫描侧一次列出，不静默丢弃。 */
    fun batchIssues(models: List<RoadsidePavilionFormModel>): List<String> {
        val out = ArrayList<String>()
        for (model in models) {
            out.addAll(issuesOf(model))
        }
        return out
    }

    /** 通风比是否达标：达到适中档及以上才算通风可用，闭塞档单列待改。 */
    fun ventUsable(model: RoadsidePavilionFormModel): Boolean {
        if (!model.isValid()) return false
        return ratioBand(model.ventilationRatio) != "闭塞"
    }

    /** 面积格式化：保留两位小数，避免列表出现长串浮点尾数。 */
    private fun formatArea(area: Double): String {
        val scaled = Math.round(area * 100.0) / 100.0
        return "${scaled} ㎡"
    }

    /** 通风比格式化：保留两位小数，比率本身不截断，仅展示层取精度。 */
    private fun formatRatio(ratio: Double): String {
        val scaled = Math.round(ratio * 100.0) / 100.0
        return scaled.toString()
    }

    companion object {
        // 通风闭塞线（通风比）：低于此值视为立面敞开不足
        const val RATIO_BAND_LOW: Double = 1.5
        // 通风通透线（通风比）：高于此值视为四面通透
        const val RATIO_BAND_HIGH: Double = 3.0
        // 中亭待客线：达到此人数记中亭
        const val CAPACITY_MID: Int = 4
        // 大亭待客线：达到此人数记大亭
        const val CAPACITY_HIGH: Int = 10
    }
}
