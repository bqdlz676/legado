package io.legado.app.core.host.stableyardblank

// 六种兜底包（stableyardblank）：空马具、零驮载、负肩高、参数全 NaN、
// 极巨超限、极微下限六类输入，各返回确定对象。禁 null、禁抛异常。

/**
 * 兜底输入种类。
 * 六种对应现实排障里最常见的脏输入：未填、填了零、填反方向、没算出来（NaN）、
 * 填爆上限、填破下限；种类写死枚举，上层按种类走不同兜底展示。
 */
enum class BlankKind(val label: String) {
    /** 空马具：规格整体缺失，按零值兜底。 */
    EMPTY_TACK("空马具"),

    /** 零驮载：驮载量为零，合法空载，保留零值。 */
    ZERO_LOAD("零驮载"),

    /** 负肩高：肩高方向填反，回收到合法下限。 */
    NEGATIVE_SHOULDER("负肩高"),

    /** 参数全 NaN：计算残留或未填，按零值兜底。 */
    ALL_NAN("参数全 NaN"),

    /** 极巨：数值超上限，截断到上限。 */
    OVERSIZE("极巨超限"),

    /** 极微：数值低于下限，回收到下限。 */
    UNDERSIZE("极微下限")
}

/** 兜底结果码：与六种种类一一对应，另留未知种类码便于枚举被扩展时拦截。 */
enum class BlankCode {
    /** 空马具兜底。 */
    FALLBACK_EMPTY,

    /** 零驮载兜底。 */
    FALLBACK_ZERO,

    /** 负肩高兜底。 */
    FALLBACK_NEGATIVE,

    /** NaN 参数兜底。 */
    FALLBACK_NAN,

    /** 极巨超限兜底。 */
    FALLBACK_OVERSIZE,

    /** 极微下限兜底。 */
    FALLBACK_UNDERSIZE,

    /** 未识别的种类：兜底为零值并标记未知。 */
    UNKNOWN_KIND
}

/** 兜底严重度：按脏值偏离合法区间的程度分级，便于上层决定提示强度。 */
enum class BlankSeverity(val label: String) {
    /** 无严重度：零值空载，合法可用。 */
    NONE("无碍"),

    /** 低：缺失或 NaN，补录即可。 */
    LOW("轻微"),

    /** 中：方向填反，已回收。 */
    MEDIUM("中等"),

    /** 高：破上下限，截断回收需复核。 */
    HIGH("较重")
}

/**
 * 兜底修复明细：原始值、回收值、差值与严重度打包。
 * delta 为回收值减原始值，正值表示向上回收，负值表示向下截断；
 * 留明细是为了让上层看出兜底改动了多少，而不是只看到最终值。
 */
data class BlankRepair(
    val kind: BlankKind?,
    val raw: Double,
    val repaired: Double,
    val delta: Double,
    val severity: BlankSeverity,
    val code: BlankCode
)

/** 合法回收区间常量集中处：宿主截断与测试断言都从这里取边界。 */
object BlankBounds {
    /** 回收下限（厘米口径）。 */
    const val LOWER = 80.0

    /** 回收上限（厘米口径）。 */
    const val UPPER = 200.0
}

/**
 * 兜底状态。
 * repaired 为回收后的确定数值；stable 表示回收值是否落在合法可用区间；
 * note 说明兜底口径，便于上层展示与追溯。对象字段永不为 null。
 */
data class BlankState(
    val kind: BlankKind?,
    val repaired: Double,
    val code: BlankCode,
    val note: String,
    val stable: Boolean
)

/** 事件契约：一次兜底被解析，或状态复位。 */
sealed class BlankEvent {
    /** 某种类输入被提交兜底解析。 */
    data class Resolved(val kind: BlankKind) : BlankEvent()

    /** 状态复位。 */
    data object Reset : BlankEvent()
}

/** 宿主动作：解析兜底，或复位。 */
sealed class BlankHostAction {
    /** 按种类与原始值解析兜底。 */
    data class Resolve(val kind: BlankKind, val raw: Double) : BlankHostAction()

    /** 复位。 */
    data object Reset : BlankHostAction()
}
