package io.legado.app.core.host.windowpaperblank

// 空态兜底口径：六种脏入参（空格格/零宽/负格数/全 NaN/极巨/极微）各返回确定对象，
// 禁止 null、禁止抛异常；合法输入走 CLEAN 直通。本包纯 JVM，无平台依赖。

/**
 * 兜底类别。
 * CLEAN 表示入参合法、直通保留；其余六类对应六种边界脏输入。
 * 为什么类别用枚举而不是布尔：界面需要按类别展示不同兜底提示，
 * 单一布尔无法区分“零宽”与“负格数”两种成因。
 */
enum class WindowPaperBlankKind(
    // 类别展示名
    val label: String,
    // 稳定消息码，供界面与日志按码取文案
    val code: String
) {
    // 合法直通
    CLEAN("正常", "clean"),
    // 空格格：横或纵格数为 0
    EMPTY_GRID("空格格", "empty_grid"),
    // 零宽：宽或高为 0
    ZERO_WIDTH("零宽", "zero_width"),
    // 负格数：横或纵格数为负
    NEGATIVE_COLS("负格数", "negative_cols"),
    // 全 NaN：宽高尺寸为脏值（NaN/无穷）；格数为 Int 口径不存在 NaN
    ALL_NAN("全NaN", "all_nan"),
    // 极巨：尺寸或格数超上限
    HUGE("极巨", "huge"),
    // 极微：尺寸低于下限
    TINY("极微", "tiny")
}

/** 待探测输入：宽高 cm 与横纵格数，全部按原始值保留，不做入口清洗。 */
data class WindowPaperBlankInput(
    // 帘宽 cm
    val widthCm: Double,
    // 帘高 cm
    val heightCm: Double,
    // 横向格数
    val cols: Int,
    // 纵向格数
    val rows: Int
) {
    companion object {
        /** 默认输入：取兜底常量中的默认尺寸与格数，供空态占位与测试基准使用。 */
        fun default(): WindowPaperBlankInput {
            return WindowPaperBlankInput(
                widthCm = WindowPaperBlankConstants.DEFAULT_CM,
                heightCm = WindowPaperBlankConstants.DEFAULT_CM,
                cols = WindowPaperBlankConstants.DEFAULT_COUNT,
                rows = WindowPaperBlankConstants.DEFAULT_COUNT
            )
        }
    }
}

/**
 * 兜底判定结果。
 * normalized 字段为清洗后的安全值，任何类别都给出确定数值；
 * handled 恒为 true（本包不抛异常、不留空态），messageCode 回写类别码。
 */
data class WindowPaperBlankVerdict(
    // 命中类别
    val kind: WindowPaperBlankKind,
    // 清洗后宽度 cm
    val normalizedWidthCm: Double,
    // 清洗后高度 cm
    val normalizedHeightCm: Double,
    // 清洗后横向格数
    val normalizedCols: Int,
    // 清洗后纵向格数
    val normalizedRows: Int,
    // 是否已兜底处理：恒 true，保留字段供上层区分“未探测”与“已兜底”
    val handled: Boolean,
    // 类别消息码
    val messageCode: String
)

/** 宿主状态机：待输入 / 已兜底。本口径不存在失败态，脏输入也走 Handled。 */
sealed class WindowPaperBlankState {
    // 待输入
    data object Idle : WindowPaperBlankState()

    // 已出兜底结果
    data class Handled(val verdict: WindowPaperBlankVerdict) : WindowPaperBlankState()
}

/** 宿主动作：探测输入 / 复位。 */
sealed class WindowPaperBlankAction {
    // 给定输入触发兜底判定
    data class Probe(val input: WindowPaperBlankInput) : WindowPaperBlankAction()

    // 复位回空态
    data object Reset : WindowPaperBlankAction()
}

/** 兜底常量：上下限与默认值集中处，改口径只动本对象。 */
object WindowPaperBlankConstants {
    // 尺寸下限 cm：低于此值视为极微，抬到下限
    const val MIN_CM: Double = 1.0e-3

    // 尺寸上限 cm：高于此值视为极巨，截断到上限
    const val MAX_CM: Double = 1.0e5

    // 格数上限：高于此值视为极巨，截断到上限
    const val MAX_COUNT: Int = 1_000_000

    // 格数下限：格数最小为 1
    const val MIN_COUNT: Int = 1

    // 脏值兜底默认宽 cm
    const val DEFAULT_CM: Double = 100.0

    // 脏值兜底默认格数
    const val DEFAULT_COUNT: Int = 1
}
