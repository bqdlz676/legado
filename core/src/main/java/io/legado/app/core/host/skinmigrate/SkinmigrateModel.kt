package io.legado.app.core.host.skinmigrate

/**
 * 旧皮肤迁移纯数据模型（为什么这样做：把旧版扁平色表迁成新令牌表的收口过程
 * 拆成不可变快照与待人工确认项；适用条件：纯 JVM 调度层，只做键位映射与冲突
 * 登记，不碰 Compose，四包互不 import）。
 */

/** 新令牌表种类：纸 / 墨 / 金 / 朱（本包独立枚举，不依赖 skintoken 包）。 */
enum class MigrateToken {

    /** 纸：书页底色。 */
    PAPER,

    /** 墨：正文墨色。 */
    INK,

    /** 金：暖金点缀。 */
    GOLD,

    /** 朱：朱红强调。 */
    VERMILION,
}

/**
 * 待人工确认项（不可变，外部只读）。
 *
 * @property key 旧表字段名。
 * @property legacyColor 旧表携带的打包色。
 * @property reason 登记原因：UNKNOWN 无对应令牌 / CONFLICT 与表内旧值冲突。
 */
data class PendingItem(
    val key: String,
    val legacyColor: Int,
    val reason: String,
)

/**
 * 宿主状态快照（不可变，外部只读）。
 *
 * @property table 迁移落地的新令牌表。
 * @property pending 待人工确认项序列，按登记顺序排列。
 * @property migrated 已迁入表内的字段数；0 表示尚无迁移（Empty 判据⑥）。
 */
data class MigrateState(
    val table: Map<MigrateToken, Int>,
    val pending: List<PendingItem>,
    val migrated: Int,
)

/** 事件封闭集合：壳层只发事件，键位映射与冲突登记规则收口在 [SkinmigrateHost]。 */
sealed interface MigrateEvent {

    /** 导入一张旧版扁平色表；未知键入待确认，冲突字段保留表内旧值。 */
    data class Import(val legacy: Map<String, Int>, val nowMs: Long) : MigrateEvent

    /** 人工确认后摘除指定待确认项。 */
    data class Confirm(val key: String, val nowMs: Long) : MigrateEvent

    /** 复位到空态；累计统计不清零。 */
    data object Reset : MigrateEvent
}

/** 本包内收口标记：常规接受 / 冲突保留旧值 / 未知键待确认 / 拒入。 */
enum class MigrateMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 与表内旧值冲突，保留旧值并登记待确认。 */
    CONFLICT,

    /** 旧键无对应令牌，登记待确认。 */
    UNKNOWN,

    /** 打包色值非法被拒。 */
    REJECTED,
}

/** 宿主四态：Ready / Degraded（出现过冲突或未知键）/ Empty（尚无迁移）/ Failed。 */
enum class MigrateStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
