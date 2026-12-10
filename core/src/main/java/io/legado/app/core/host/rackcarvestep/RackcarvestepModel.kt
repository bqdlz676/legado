package io.legado.app.core.host.rackcarvestep

/**
 * 开凹阶·分阶注记（step 包）。
 * 把凹槽宽度划入五道工序：选材 / 开坯 / 雕峰 / 开凹 / 打磨，给出四档宽度边界与落阶判定。
 * 适用条件：越界返状态码不抛异常；边界值归属写死为左闭右开、归高阶，理由见 classify 注释。
 */

/** 分阶状态码：0 成功落阶，其余为非法入参。 */
object RackcarvestepCode {
    /** 宽度有效，已落入某一道工序。 */
    const val OK = 0

    /** 宽度为 NaN：无法比较落阶，先拦截防失真。 */
    const val ERR_NAN = 1

    /** 宽度为负：凹槽宽度不能为负。 */
    const val ERR_NEGATIVE = 2

    /** 宽度超工艺上限：超出可加工尺度，判非法。 */
    const val ERR_OVERSIZE = 3
}

/** 工序档位常量与边界表。 */
object RackcarvestepLimit {
    /** 宽度上限：超过此值视为录入或测量错误。 */
    const val MAX_WIDTH = 200.0

    /** 第一档下限：选材档无上界左限，从 0 起。 */
    const val BOUND_0 = 0.0

    /** 选材 / 开坯分界：达到 3.0 即归开坯档。 */
    const val BOUND_1 = 3.0

    /** 开坯 / 雕峰分界：达到 6.0 即归雕峰档。 */
    const val BOUND_2 = 6.0

    /** 雕峰 / 开凹分界：达到 10.0 即归开凹档。 */
    const val BOUND_3 = 10.0

    /** 开凹 / 打磨分界：达到 15.0 即归打磨档。 */
    const val BOUND_4 = 15.0
}

/** 工序名表：下标即阶号，落阶结果直接按阶号取名。 */
object RackcarvestepStage {
    /** 阶号 0：选材，备料去疵。 */
    const val SELECT = 0

    /** 阶号 1：开坯，砍出粗形。 */
    const val BLANK = 1

    /** 阶号 2：雕峰，凿出峰脊。 */
    const val CARVE = 2

    /** 阶号 3：开凹，挖出凹槽。 */
    const val NOTCH = 3

    /** 阶号 4：打磨，修光槽壁。 */
    const val POLISH = 4

    /** 按阶号取工序名，未知阶号回退"未定阶"。 */
    fun nameOf(stage: Int): String = when (stage) {
        SELECT -> "选材"
        BLANK -> "开坯"
        CARVE -> "雕峰"
        NOTCH -> "开凹"
        POLISH -> "打磨"
        else -> "未定阶"
    }
}

/** 落阶结果：阶号、工序名、本档上下界、是否恰压边界、说明；失败时阶号回退 -1。 */
data class RackcarvestepResult(
    val code: Int,
    val stage: Int,
    val stageName: String,
    val lowerBound: Double,
    val upperBound: Double,
    val boundaryHit: Boolean,
    val message: String,
)

/**
 * 分阶纯计算集合：校验、落阶、边界判定集中一处，便于单测逐档核对。
 */
object RackcarvestepCalc {

    /** 校验宽度：先 NaN 后负值再超上限，顺序与 form 包一致，避免 NaN 比较失真。 */
    fun validate(width: Double): Int {
        if (width.isNaN()) {
            return RackcarvestepCode.ERR_NAN
        }
        if (width < 0.0) {
            return RackcarvestepCode.ERR_NEGATIVE
        }
        if (width > RackcarvestepLimit.MAX_WIDTH) {
            return RackcarvestepCode.ERR_OVERSIZE
        }
        return RackcarvestepCode.OK
    }

    /**
     * 落阶判定：左闭右开，边界值归高阶。
     * 理由：卡尺读到分界值即视为材料已达到后一道工序的坯料要求，临界件不滞留前一档；
     * 例如宽度恰为 3.0 归开坯而非选材，恰为 15.0 归打磨而非开凹。打磨档无上界，≥15.0 即入。
     */
    fun classify(width: Double): Int {
        return when {
            width < RackcarvestepLimit.BOUND_1 -> RackcarvestepStage.SELECT
            width < RackcarvestepLimit.BOUND_2 -> RackcarvestepStage.BLANK
            width < RackcarvestepLimit.BOUND_3 -> RackcarvestepStage.CARVE
            width < RackcarvestepLimit.BOUND_4 -> RackcarvestepStage.NOTCH
            else -> RackcarvestepStage.POLISH
        }
    }

    /**
     * 取某档的宽度区间：下界含、上界不含；打磨档上界记为 NaN 表示无上界。
     * 适用条件：供结果字段回源展示，区间口径与 classify 判定一致。
     */
    fun bandBounds(stage: Int): Pair<Double, Double> = when (stage) {
        RackcarvestepStage.SELECT -> RackcarvestepLimit.BOUND_0 to RackcarvestepLimit.BOUND_1
        RackcarvestepStage.BLANK -> RackcarvestepLimit.BOUND_1 to RackcarvestepLimit.BOUND_2
        RackcarvestepStage.CARVE -> RackcarvestepLimit.BOUND_2 to RackcarvestepLimit.BOUND_3
        RackcarvestepStage.NOTCH -> RackcarvestepLimit.BOUND_3 to RackcarvestepLimit.BOUND_4
        RackcarvestepStage.POLISH -> RackcarvestepLimit.BOUND_4 to Double.NaN
        else -> Double.NaN to Double.NaN
    }

    /**
     * 是否恰压边界：宽度等于任一分界值即记边界命中。
     * 为什么单独标记：临界件在工序交接处最易返工，单列出来便于排产时优先复核。
     */
    fun isBoundaryHit(width: Double): Boolean {
        return width == RackcarvestepLimit.BOUND_1 ||
            width == RackcarvestepLimit.BOUND_2 ||
            width == RackcarvestepLimit.BOUND_3 ||
            width == RackcarvestepLimit.BOUND_4
    }

    /** 全部分界值表：左闭右开口径下各档交接点，供批量复核与区间展示。 */
    fun boundaries(): List<Double> {
        return listOf(
            RackcarvestepLimit.BOUND_1,
            RackcarvestepLimit.BOUND_2,
            RackcarvestepLimit.BOUND_3,
            RackcarvestepLimit.BOUND_4,
        )
    }

    /** 阶号是否有效：落在 0–4 五档之内；失败回退的 -1 判为无效。 */
    fun isValidStage(stage: Int): Boolean {
        return stage in RackcarvestepStage.SELECT..RackcarvestepStage.POLISH
    }

    /** 宽度是否为负：负值单独判定，便于校验分层报错。 */
    fun isNegative(width: Double): Boolean {
        return width < 0.0
    }

    /** 宽度是否超上限：超 200mm 视为测量或录入错误。 */
    fun isOversize(width: Double): Boolean {
        return width > RackcarvestepLimit.MAX_WIDTH
    }

    /**
     * 工序区间文字注记：按阶号给出"下界–上界"口径，供工艺卡片落档。
     * 打磨档无上界，文字标注"以上"。
     */
    fun bandLabel(stage: Int): String {
        val bounds = bandBounds(stage)
        return if (bounds.second.isNaN()) {
            "${bounds.first} 以上"
        } else {
            "${bounds.first} – ${bounds.second}"
        }
    }

    /** 槽宽观感注记：按落档给简短中文标签，不参与排序，仅供展示。 */
    fun widthLabel(width: Double): String = when (classify(width)) {
        RackcarvestepStage.SELECT -> "料窄待选材"
        RackcarvestepStage.BLANK -> "坯料成形中"
        RackcarvestepStage.CARVE -> "峰脊雕琢中"
        RackcarvestepStage.NOTCH -> "凹槽开凿中"
        RackcarvestepStage.POLISH -> "槽壁打磨中"
        else -> "未定阶"
    }

    /** 工序档总数：五阶写死为 5，供自检档位表是否齐全。 */
    fun bandCount(): Int {
        return 5
    }

    /** 取某档下界：下界含在本档内；无效阶号回退 NaN。 */
    fun lowerBoundOf(stage: Int): Double {
        return bandBounds(stage).first
    }

    /** 取某档上界：上界不含在本档内；打磨档上界为 NaN 表示无上界。 */
    fun upperBoundOf(stage: Int): Double {
        return bandBounds(stage).second
    }
}
