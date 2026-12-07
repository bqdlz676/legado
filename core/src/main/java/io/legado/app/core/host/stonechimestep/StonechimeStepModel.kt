package io.legado.app.core.host.stonechimestep

import kotlin.math.floor

/**
 * 五声阶名：宫、商、角、徵、羽。
 * 顺序写死为 0..4，对应音列自低向高的五阶；阶名注记只做制度对照，不改写音高。
 */
enum class StonechimeStep(val order: Int, val title: String) {
    GONG(0, "宫"),
    SHANG(1, "商"),
    JUE(2, "角"),
    ZHI(3, "徵"),
    YU(4, "羽");

    companion object {
        /** 按序号反查阶名；越界返回 null 由 Host 转错误态，不在枚举内抛异常。 */
        fun byOrder(order: Int): StonechimeStep? = entries.firstOrNull { it.order == order }
    }
}

/**
 * 落阶判定结果模型。
 * 边界口径写死：区间左闭右开 [low, high)，定义域上界恰好落在末阶羽；
 * 等值归属固定下来，避免复算时把边界值在两阶之间来回挪。
 */
data class StonechimeStepModel(
    val value: Double,
    val domainMin: Double,
    val domainMax: Double,
    val stepOrder: Int,
    val stepTitle: String,
    val lowBound: Double,
    val highBound: Double,
    val errorCode: Int,
    val errorMessage: String
) {
    val isValid: Boolean
        get() = errorCode == 0

    companion object {
        const val CODE_OK = 0
        const val CODE_DOMAIN_INVALID = 1
        const val CODE_BELOW_MIN = 2
        const val CODE_ABOVE_MAX = 3
        const val CODE_NON_FINITE = 4

        /** 五阶等分宽度：定义域总长除以五。 */
        fun intervalWidth(domainMin: Double, domainMax: Double): Double =
            (domainMax - domainMin) / StonechimeStep.values().size

        /** 错误态快照：阶号记 -1，边界归零，不出现可空字段。 */
        fun failure(
            value: Double,
            domainMin: Double,
            domainMax: Double,
            code: Int,
            message: String
        ): StonechimeStepModel = StonechimeStepModel(
            value = value,
            domainMin = domainMin,
            domainMax = domainMax,
            stepOrder = -1,
            stepTitle = "",
            lowBound = 0.0,
            highBound = 0.0,
            errorCode = code,
            errorMessage = message
        )
    }
}

/**
 * 落阶纯函数计算器。
 * 等分五段：第 k 段为 [min + k·w, min + (k+1)·w)；
 * value 恰等于 max 时索引会算到 5，按写死口径归入末阶羽。
 */
object StonechimeStepMath {

    /** 计算阶号；前提：值域合法、value 在域内且为有限数。 */
    fun resolveOrder(value: Double, domainMin: Double, domainMax: Double): Int {
        val width = StonechimeStepModel.intervalWidth(domainMin, domainMax)
        val offset = value - domainMin
        var index = floor(offset / width).toInt()
        if (index < 0) {
            index = 0
        }
        // 上界等值归属：恰好等于 domainMax 时索引溢出到 5，钳回末阶。
        if (index >= StonechimeStep.values().size) {
            index = StonechimeStep.values().size - 1
        }
        return index
    }

    /** 取某一阶的左右边界；左闭右开，末阶上界即定义域上界。 */
    fun bounds(order: Int, domainMin: Double, domainMax: Double): Pair<Double, Double> {
        val width = StonechimeStepModel.intervalWidth(domainMin, domainMax)
        val low = domainMin + order * width
        val high = if (order == StonechimeStep.values().size - 1) {
            domainMax
        } else {
            domainMin + (order + 1) * width
        }
        return low to high
    }

    /**
     * 阶距评语：value 落在阶内的相对位置，0 为阶首、1 为阶尾。
     * 适用条件：阶号合法、阶宽为正；只做注记，不参与排序。
     */
    fun withinStepRatio(order: Int, value: Double, domainMin: Double, domainMax: Double): Double {
        val (low, high) = bounds(order, domainMin, domainMax)
        if (high <= low) {
            return 0.0
        }
        val raw = (value - low) / (high - low)
        return raw.coerceIn(0.0, 1.0)
    }

    /**
     * 五阶边界表：逐阶给出序号、阶名、左右边界，供注记层画阶位刻度。
     * 适用条件：值域合法；表内顺序与枚举序一致，不另行排序。
     */
    fun boundaryTable(domainMin: Double, domainMax: Double): List<StonechimeStepBound> {
        return StonechimeStep.values().map { step ->
            val (low, high) = bounds(step.order, domainMin, domainMax)
            StonechimeStepBound(step.order, step.title, low, high)
        }
    }

    /**
     * 阶序轮转：在五声环上平移 delta 阶，超出按五取模回绕。
     * 为什么用取模：五声循环相生，平移不应出现第六阶，回绕口径写死。
     */
    fun rotateOrder(order: Int, delta: Int): Int {
        val size = StonechimeStep.values().size
        return ((order + delta) % size + size) % size
    }
}

/** 单阶边界条目：序号、阶名、左界、右界，不可变。 */
data class StonechimeStepBound(
    val order: Int,
    val title: String,
    val lowBound: Double,
    val highBound: Double
)
