package io.legado.app.core.host.soakgrindstep

/**
 * soakgrindstep —— 点浆分阶模型。
 * 口径：按浆温把一锅浆切进五个工艺阶段（磨浆/滤渣/煮浆/点浆/蹲脑），
 * 给出四档温区边界与落阶判定；边界值归属在宿主层写死，不在模型里含糊处理。
 */

/** 五阶编号：顺序即工艺先后，统计与展示都按这个编号排列。 */
object SoakgrindStage {
    /** 磨浆：冷浆研磨阶段，温度最低。 */
    const val GRIND = 0

    /** 滤渣：磨后滤除豆渣的温区。 */
    const val STRAIN = 1

    /** 煮浆：加热升温、浆体熟透的温区。 */
    const val BOIL = 2

    /** 点浆：降温后下卤水/石膏凝结的温区。 */
    const val CURD = 3

    /** 蹲脑：凝结后保温静置定型的温区。 */
    const val REST = 4
}

/** 错误码：0 成立；NaN 与负温分开报，全程不抛异常。 */
object SoakgrindCode {
    /** 成立：温度可落阶。 */
    const val OK = 0

    /** 温度为 NaN：无法比较区间，先拦在最前。 */
    const val TEMP_NAN = 1

    /** 温度为负：摄氏温度不可能为负，视为录入错误。 */
    const val TEMP_NEG = 2

    /** 温度为无穷大：非有限值，无法比较温区落阶。 */
    const val TEMP_INFINITE = 3
}

/**
 * 四档温区边界（摄氏度）。
 * 为什么只存四个数：五阶需要四条分界，边界本身不含归属，归属规则写在宿主注释里。
 */
object SoakgrindBounds {
    /** 磨浆 / 滤渣分界：40℃。 */
    const val B1 = 40.0

    /** 滤渣 / 煮浆分界：60℃。 */
    const val B2 = 60.0

    /** 煮浆 / 点浆分界：85℃。 */
    const val B3 = 85.0

    /** 点浆 / 蹲脑分界：98℃。 */
    const val B4 = 98.0

    /** 边界列表，供统计层逐档核对；顺序从低到高。 */
    fun all(): List<Double> = listOf(B1, B2, B3, B4)
}

/**
 * 落阶结果：温区编号、中文名、是否压在边界上、错误码与说明。
 * 非法时阶段编号回退为 -1，绝不给出一个看似合法的阶段。
 */
data class SoakgrindResult(
    val tempC: Double,
    val stageCode: Int,
    val stageName: String,
    val atBoundary: Boolean,
    val errorCode: Int,
    val message: String,
) {
    /** 是否可落阶：错误码为 0 才算判定成立。 */
    val isValid: Boolean
        get() = errorCode == SoakgrindCode.OK
}

/** 各阶段工艺温区（摄氏度，闭区间）：供落阶后复核温度是否落在该阶常规窗口内。 */
object SoakgrindWindow {
    /** 磨浆常规窗口：常温冷水研磨。 */
    val GRIND = 0.0 to 39.0

    /** 滤渣常规窗口：温滤防止浆体凝固堵筛。 */
    val STRAIN = 40.0 to 59.0

    /** 煮浆常规窗口：升温熟透但不假沸。 */
    val BOIL = 60.0 to 84.0

    /** 点浆常规窗口：降温到凝结温度下卤。 */
    val CURD = 85.0 to 97.0

    /** 蹲脑常规窗口：保温静置定型。 */
    val REST = 98.0 to 110.0

    /** 按阶段编号取窗口；未知编号回退 0~0，不返回 null。 */
    fun of(stageCode: Int): Pair<Double, Double> = when (stageCode) {
        SoakgrindStage.GRIND -> GRIND
        SoakgrindStage.STRAIN -> STRAIN
        SoakgrindStage.BOIL -> BOIL
        SoakgrindStage.CURD -> CURD
        SoakgrindStage.REST -> REST
        else -> 0.0 to 0.0
    }
}

/** 工艺先后顺序：阶段编号即按此排列，相邻判定与序列统计都用它。 */
object SoakgrindOrder {
    /** 从先到后的阶段编号列表。 */
    fun sequence(): List<Int> = listOf(
        SoakgrindStage.GRIND,
        SoakgrindStage.STRAIN,
        SoakgrindStage.BOIL,
        SoakgrindStage.CURD,
        SoakgrindStage.REST,
    )
}

/** 阶段编号到中文名的对照：宿主与统计共用，避免两处文案漂移。 */
object SoakgrindName {
    /** 按编号取中文名；未知编号兜底为“未定阶”，不返回 null。 */
    fun of(code: Int): String = when (code) {
        SoakgrindStage.GRIND -> "磨浆"
        SoakgrindStage.STRAIN -> "滤渣"
        SoakgrindStage.BOIL -> "煮浆"
        SoakgrindStage.CURD -> "点浆"
        SoakgrindStage.REST -> "蹲脑"
        else -> "未定阶"
    }
}
