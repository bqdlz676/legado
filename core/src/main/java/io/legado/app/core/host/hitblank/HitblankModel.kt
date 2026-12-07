package io.legado.app.core.host.hitblank

/**
 * 搜索空态文案装配模型。纯 JVM 纯数据；本包自声明空态场景、文案载体与四态枚举，
 * 不引用其余三包。
 *
 * 三种空态：关键词为空、正文为空、无命中；各自给主文案键与建议键，
 * 视觉层按键取词，不在渲染层拼空态文案。
 */

/** 空态场景枚举。 */
enum class BlankKind {

    /** 关键词为空。 */
    EmptyKeyword,

    /** 正文为空。 */
    EmptyText,

    /** 关键词与正文都有，但没有命中。 */
    NoMatch,
}

/** 一条空态文案装配结果：主文案键、建议键、是否给建议动作。 */
data class BlankCopy(
    val copyKey: String,
    val suggestKey: String,
    val suggestable: Boolean,
)

/**
 * 空态快照（不可变，外部只读）。
 *
 * @property kindCode 场景码（empty_keyword / empty_text / no_match）；空闲态为空串
 * @property copyKey 主文案键
 * @property suggestKey 建议文案键
 * @property suggestable 是否给建议动作
 * @property keywordLength 上报时关键词长度；供长词无命中弱化引导
 * @property nowMs 回执时刻入参；本包不读系统钟，只原样留痕
 */
data class BlankSnapshot(
    val kindCode: String,
    val copyKey: String,
    val suggestKey: String,
    val suggestable: Boolean,
    val keywordLength: Int,
    val nowMs: Long,
)

/** 空态链封闭事件集合：动作收口在 [HitblankHost]。 */
sealed interface BlankEvent {

    /** 上报一个已知空态场景；[keywordLength] 为关键词长度。 */
    data class Report(
        val kind: BlankKind,
        val keywordLength: Int,
        val nowMs: Long,
    ) : BlankEvent

    /** 上报原始场景码；未登记码进入 Failed。 */
    data class ReportRaw(
        val code: String,
        val keywordLength: Int,
        val nowMs: Long,
    ) : BlankEvent

    /** 关闭空态提示，回到空闲态。 */
    data object Dismiss : BlankEvent

    /** 复位：回到空闲态；累计统计不清零。 */
    data object Reset : BlankEvent
}

/** 事件回执标记：OK 规则通过；INVALID 被规则拦截。 */
enum class BlankMark {

    OK,
    INVALID,
}

/**
 * 宿主显式四态：
 * [Ready] 空态文案齐备；[Degraded] 长词无命中，建议弱化；
 * [Empty] 尚未上报场景；[Failed] 未知场景码。
 */
sealed interface BlankHostState {

    /** 场景文案与建议齐备。 */
    data class Ready(
        val snapshot: BlankSnapshot,
    ) : BlankHostState

    /** 长词无命中：仍给文案，建议入口弱化。 */
    data class Degraded(
        val snapshot: BlankSnapshot,
    ) : BlankHostState

    /** 空闲态：尚未上报场景。 */
    data class Empty(
        val snapshot: BlankSnapshot,
    ) : BlankHostState

    /** 未知场景码：携带可读原因码，等待下一次合法回执恢复。 */
    data class Failed(
        val reasonCode: String,
        val snapshot: BlankSnapshot,
    ) : BlankHostState
}

/** 宿主显式状态枚举，供视觉层按态分流；与 [BlankHostState] 一一对应。 */
enum class BlankStage {

    Ready,
    Degraded,
    Empty,
    Failed,
}
