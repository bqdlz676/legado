package io.legado.app.core.host.bookseal

/**
 * 藏书印纯数据模型：书籍详情页的闲章 / 名章，按印面尺寸与泥色算落印位置与残缺感。
 * 为什么这样做：归一状态与事件收口在本包，Host 只做纯函数迁移，不持有 UI / 平台类型；
 * 适用条件：三包互不 import，本包独立声明事件、角色标记与阶段枚举，不引用其他 host 包。
 */

/**
 * 落印印面（不可变快照，外部只读）。
 *
 * @property sizeMm 印面边长（mm），已钳到 [8, 40]。
 * @property inkKind 泥色："朱砂" / "花青" / "墨"，非法值回落 "朱砂"。
 * @property chipped 是否残缺；印面 < 12mm 自动置 true（小印易残）。
 */
data class SealImpression(
    val sizeMm: Float,
    val inkKind: String,
    val chipped: Boolean,
)

/**
 * 藏书印状态快照。
 *
 * @property impression 当前印面；null 表示尚未落印。
 * @property anchor 落印位置："右下"（≤20mm）/ "右下偏内"（>20mm）。
 */
data class BooksealState(
    val impression: SealImpression?,
    val anchor: String,
)

/** 事件封闭集合：印面侧发动作，迁移规则收口在 [BooksealHost]。 */
sealed interface BooksealEvent {
    /** 设印面尺寸（mm）；越界钳到 [8, 40]，<12mm 自动置残缺（判据①③）。 */
    data class SetSize(val mm: Float) : BooksealEvent

    /** 设泥色；白名单外回落 "朱砂"（判据②）。 */
    data class SetInk(val kind: String) : BooksealEvent

    /** 落印；未设尺寸时被拒（判据④）。 */
    data object Stamp : BooksealEvent

    /** 复位到未落印空态。 */
    data object Reset : BooksealEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 非法泥色 / 小印残缺 / 输入被拒 / 完成落印。 */
enum class BooksealRole {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 印面尺寸越界被钳回。 */
    CLAMPED,

    /** 泥色不在白名单，回落朱砂。 */
    INVALID,

    /** 小印（<12mm）自动置残缺。 */
    CHIPPED,

    /** 非法输入被挡回（含未设尺寸落印）。 */
    REJECTED,

    /** 完成一次落印。 */
    STAMPED,
}

/** 宿主四态：Ready / Degraded（有 clamped / invalid / chipped）/ Empty（未落印）/ Failed（携带 reason）。 */
enum class BooksealStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
