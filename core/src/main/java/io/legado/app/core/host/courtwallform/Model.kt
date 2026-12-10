package io.legado.app.core.host.courtwallform

/**
 * 围合形制（courtwallform）模型层。
 * 为什么把常量、错误码与数据形状集中在此：Host 只做编排与校验，Stats 只做派生统计，
 * 口径阈值一旦需要调整，只改本文件一处，避免魔数散落在业务代码里。
 * 适用条件：本层不依赖任何平台 API，纯 Kotlin 数据结构，可在 JVM 单测里直接构造。
 */

/** 形制计算的口径常量；每条注释写明取值依据与适用边界。 */
object FormSpec {
    /** 墙长下限（米）：低于该值围不出闭合轮廓，交由兜底口径按空围墙处理。 */
    const val MIN_WALL_LENGTH = 0.5
    /** 墙长上限（米）：超出视为录入极巨值，校验层拒绝而不是硬算面积。 */
    const val MAX_WALL_LENGTH = 500.0
    /** 墙宽下限（米）：矩形围屋的短边下限，与墙长下限同口径。 */
    const val MIN_WALL_WIDTH = 0.5
    /** 墙厚下限（米）：夯土墙常见厚度下限，低于此值结构上不成立。 */
    const val MIN_WALL_THICKNESS = 0.05
    /** 墙厚上限（米）：厚到吃掉内部空间之前的物理上限，越界另行判定。 */
    const val MAX_WALL_THICKNESS = 20.0
    /** 角楼数量上限：围屋转角有限，超出部分不增加覆盖角。 */
    const val MAX_TOWERS = 8
    /** 标准墙高（米）：本模型不接收高度入参，按围屋常见檐高折算墙身体积。 */
    const val STANDARD_WALL_HEIGHT = 6.0
    /** 单座角楼覆盖视野角（度）：一座转角楼扼守四分之一周向。 */
    const val DEG_PER_TOWER = 90.0
    /** 周向总角度：覆盖角封顶值。 */
    const val FULL_CIRCLE_DEG = 360.0
    /** 单座角楼平均扼守的转角数：方形围屋四个转角，楼数超过四时不再增配。 */
    const val MAX_ACTIVE_TOWERS = 4
}

/** 形制校验错误码；0 为成功，非零表示越界。Host 以返回码代替抛异常。 */
object FormCode {
    /** 计算成功。 */
    const val OK = 0
    /** 墙长不是有限数值（NaN 或 ±Infinity）。 */
    const val LENGTH_NON_FINITE = 1
    /** 墙长小于等于 0，围不出轮廓。 */
    const val LENGTH_NON_POSITIVE = 2
    /** 墙宽不是有限数值。 */
    const val WIDTH_NON_FINITE = 3
    /** 墙宽小于等于 0。 */
    const val WIDTH_NON_POSITIVE = 4
    /** 墙厚不是有限数值。 */
    const val THICKNESS_NON_FINITE = 5
    /** 墙厚为负，物理上不存在。 */
    const val THICKNESS_NEGATIVE = 6
    /** 墙厚吃掉内部空间，净边长非正。 */
    const val THICKNESS_EATS_INTERIOR = 7
    /** 角楼数为负。 */
    const val TOWERS_NEGATIVE = 8
    /** 角楼数超过配置上限。 */
    const val TOWERS_OVER_CAP = 9
}

/** 规模档位：按外轮廓面积划分，供统计层落档使用。 */
enum class SizeBand {
    /** 无围合：错误结果或面积为零。 */
    NONE,

    /** 小型：不足一百平方米的小院。 */
    SMALL,

    /** 中型：一百至六百平方米的常规围屋。 */
    MEDIUM,

    /** 大型：六百至一千五百平方米的大族围屋。 */
    LARGE,

    /** 巨型：一千五百平方米以上的超大型围寨。 */
    HUGE;

    /** 中文档位名，便于结果直接展示；枚举名保持英文，展示文案集中在此。 */
    fun label(): String = when (this) {
        NONE -> "无围合"
        SMALL -> "小型"
        MEDIUM -> "中型"
        LARGE -> "大型"
        HUGE -> "巨型"
    }
}

/** 方形围屋原始入参：单侧墙长、墙厚（米）与角楼数；不做加工，校验在 Host 完成。 */
data class FormInput(
    val length: Double,
    val thickness: Double,
    val towers: Int,
)

/** 矩形围屋原始入参：长边、短边、墙厚（米）与角楼数；用于长方围龙屋变体。 */
data class RectFormInput(
    val length: Double,
    val width: Double,
    val thickness: Double,
    val towers: Int,
)

/** 方形形制结果：非法入参也返回确定对象，数值字段填安全默认 0，绝不返回 null。 */
data class FormOutput(
    val ok: Boolean,
    val code: Int,
    val message: String,
    val outerArea: Double,
    val netArea: Double,
    val wallVolume: Double,
    val towerCoverageAngle: Double,
    val towersUsed: Int,
)

/** 矩形形制结果：字段口径与方形一致，外轮廓按长边乘短边计算。 */
data class RectFormOutput(
    val ok: Boolean,
    val code: Int,
    val message: String,
    val outerArea: Double,
    val netArea: Double,
    val perimeter: Double,
    val wallVolume: Double,
    val towerCoverageAngle: Double,
    val towersUsed: Int,
)
