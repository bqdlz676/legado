package io.legado.app.ui.rss

/**
 * 订阅分组重命名 / 撞名裁决 / 分组并入链路的 sealed 状态、事件、分组快照与阈值定义（纯 Kotlin，不碰平台 / 视图类型）。
 *
 * 为什么存在：分组在「正常改名 / 撞名待裁决 / 两组合并 / 空名拒绝 / 组不存在 / 超长拒绝 / 组数超限」之间有多条出口。
 * 若用一个可空分组表加一个错误串，撞名会被静默覆盖、空组残留、订阅归属被悄悄挪动；本件把每个出口钉成 sealed 分支，
 * 两侧组快照、订阅数、来源数与原因随态携带，消费方按态穷尽，禁 `null` 兜底、禁静默降级。
 *
 * 〔分工〕本件只定义状态、事件、快照与阈值；归一、撞名判定、并入守恒规则见 [RssGroupRenamer]。
 * 〔边界〕本件不涉及未读计数；未读口径见同包 [UnreadGroupState] / [UnreadCounter]，勿复用其计数口径。
 */

/**
 * 分组重命名链路集中阈值：魔法数只在此处出现一次，改口径只改本对象，调用方与测试都回源这里。
 */
object RenameLimits {

    /**
     * 组名允许的最大码元（Char）数；超出显式拒绝，不截断、不静默缩短。
     *
     * 〔W21 锚点〕规格切片 `docs/落文-规格切片/` 全目录检索无 RSS 分组名长度上限条目：切片-10 书架页、
     * 切片-25 卡片设计规格只定书目 / 卡片文案，不定 RSS 分组名；仓内既有分组实现
     * （`app/src/main/java/io/legado/app/ui/rss/source/manage/RssSourceViewModel.kt:135` `upGroup`）
     * 亦未设长度守卫。兜底取 40 个码元：对齐分组标签在列表行单行展示的常见上限，待规格件确认后回源改一处。
     */
    const val MAX_NAME_LENGTH: Int = 40

    /**
     * 允许登记的分组槽位上限；达到后引入新标签显式拒绝，由调用方先并入腾槽，不静默丢组。
     *
     * 〔W21 锚点〕规格切片无 RSS 分组条数上限条目，仓内亦无既有组数常量。兜底取 200：对齐侧边栏分组
     * 可滚动列表的常见容量量级，待规格件确认后回源改一处。
     */
    const val MAX_GROUP_COUNT: Int = 200
}

/**
 * 单个分组快照：组名、订阅数、来源数；只携纯数据字段，不挂视图对象、数据库实体或源引用。
 *
 * @property name 归一后的组名（去首尾空白、内部连续空白压为单个空格）
 * @property subscriptionCount 组内订阅数（订阅条目登记口径）
 * @property sourceCount 组内来源数（去重订阅源口径）
 */
data class RssGroup(
    val name: String,
    val subscriptionCount: Int,
    val sourceCount: Int,
)

/** 状态原因码：与 sealed 分支一一对应，供上层按码分支提示，不靠匹配字符串猜状态。 */
enum class RenameReasonCode {
    /** 已重命名：旧组标签换成新标签，订阅数与来源数归属不变。 */
    RENAMED,

    /** 撞名待裁决：新标签与既有组大小写不敏感撞名，未覆盖既有组，等待调用方选择合并或放弃。 */
    CONFLICT_PENDING,

    /** 已并入：被并组并入目标组，订阅数与来源数守恒相加，被并组清除且不丢订阅。 */
    MERGED,

    /** 空名拒绝：归一后为空串或纯空白，不落空白分组。 */
    REJECT_BLANK,

    /** 组不存在拒绝：操作落在台账中未登记的分组标签。 */
    REJECT_UNKNOWN,

    /** 超长拒绝：组名码元数超 [RenameLimits.MAX_NAME_LENGTH]。 */
    REJECT_TOO_LONG,

    /** 组数超限拒绝：引入新标签时已有分组达 [RenameLimits.MAX_GROUP_COUNT]，拒绝新增槽位。 */
    REJECT_GROUP_LIMIT,
}

/**
 * 分组重命名链路状态（sealed 七态；调用方按原因码 / 按分支穷尽，禁 `null` 兜底、禁静默降级）。
 */
sealed interface RssGroupRenameState {

    /** 状态原因码；与本分支一一对应。 */
    val reasonCode: RenameReasonCode

    /**
     * 已重命名：旧组标签换成新标签，只改标签，订阅数与来源数保持原值不动。
     *
     * @property originalName 改名前的组名（台账登记的归一形式）
     * @property newName 归一后的新组名
     * @property groups 改名后的分组快照表
     */
    data class Renamed(
        val originalName: String,
        val newName: String,
        val groups: List<RssGroup>,
    ) : RssGroupRenameState {
        override val reasonCode: RenameReasonCode = RenameReasonCode.RENAMED
    }

    /**
     * 撞名待裁决：新标签与既有组大小写不敏感撞名；不静默覆盖既有组，两侧组快照与订阅数 / 来源数随态携带，
     * 由调用方选择「两组合并」或「拒绝并保留原标签」。
     *
     * @property renamingGroup 发起改名的旧组快照（携其订阅数与来源数）
     * @property existingGroup 与新标签撞名的既有组快照（携其订阅数与来源数）
     * @property retainedGroups 裁决前原样保留的分组表，未做任何覆盖
     */
    data class ConflictPending(
        val renamingGroup: RssGroup,
        val existingGroup: RssGroup,
        val retainedGroups: List<RssGroup>,
    ) : RssGroupRenameState {
        override val reasonCode: RenameReasonCode = RenameReasonCode.CONFLICT_PENDING
    }

    /**
     * 已并入：被并组并入目标组，订阅数与来源数守恒相加；被并组从分组表清除，其订阅不丢、不复制第二份。
     *
     * @property targetGroup 并入后的目标组快照（携带合并后的新订阅数与新来源数）
     * @property absorbedGroup 被并组的并入前快照（供裁决留痕）
     * @property groups 并入后的分组快照表（被并组已移除）
     */
    data class Merged(
        val targetGroup: RssGroup,
        val absorbedGroup: RssGroup,
        val groups: List<RssGroup>,
    ) : RssGroupRenameState {
        override val reasonCode: RenameReasonCode = RenameReasonCode.MERGED
    }

    /**
     * 空名拒绝：归一后为空串或纯空白；不写回空白分组，保留迁移前分组表。
     *
     * @property reason 可展示的拒绝原因说明
     * @property retainedGroups 迁移前分组表快照，原样保留
     */
    data class RejectedBlank(
        val reason: String,
        val retainedGroups: List<RssGroup>,
    ) : RssGroupRenameState {
        override val reasonCode: RenameReasonCode = RenameReasonCode.REJECT_BLANK
    }

    /**
     * 组不存在拒绝：操作落在台账中未登记的分组标签；不新增、不挪订阅，保留迁移前分组表。
     *
     * @property reason 可展示的拒绝原因说明
     * @property retainedGroups 迁移前分组表快照，原样保留
     */
    data class RejectedUnknown(
        val reason: String,
        val retainedGroups: List<RssGroup>,
    ) : RssGroupRenameState {
        override val reasonCode: RenameReasonCode = RenameReasonCode.REJECT_UNKNOWN
    }

    /**
     * 超长拒绝：组名码元数超 [RenameLimits.MAX_NAME_LENGTH]；不截断、不缩短，保留迁移前分组表。
     *
     * @property reason 可展示的拒绝原因说明
     * @property retainedGroups 迁移前分组表快照，原样保留
     */
    data class RejectedTooLong(
        val reason: String,
        val retainedGroups: List<RssGroup>,
    ) : RssGroupRenameState {
        override val reasonCode: RenameReasonCode = RenameReasonCode.REJECT_TOO_LONG
    }

    /**
     * 组数超限拒绝：引入新标签时已有分组达 [RenameLimits.MAX_GROUP_COUNT]；拒绝新增槽位，
     * 由调用方先并入腾槽，保留迁移前分组表。
     *
     * @property reason 可展示的拒绝原因说明
     * @property retainedGroups 迁移前分组表快照，原样保留
     */
    data class RejectedGroupLimit(
        val reason: String,
        val retainedGroups: List<RssGroup>,
    ) : RssGroupRenameState {
        override val reasonCode: RenameReasonCode = RenameReasonCode.REJECT_GROUP_LIMIT
    }
}

/**
 * 分组重命名链路事件（sealed 两类：改名、并入）。
 */
sealed interface RssGroupRenameEvent {

    /**
     * 改名：把 [oldName] 标签换成 [newName]；撞名不覆盖，落待裁决态由调用方选择。
     *
     * @property oldName 原分组标签（大小写不敏感匹配台账）
     * @property newName 拟用的新分组标签（归一后比较）
     */
    data class Rename(
        val oldName: String,
        val newName: String,
    ) : RssGroupRenameEvent

    /**
     * 并入：把 [absorbedName] 并入 [targetName]；两侧计数守恒相加，被并组清除且不丢订阅。
     *
     * @property targetName 保留下来的目标组标签
     * @property absorbedName 待清除的被并组标签
     */
    data class Merge(
        val targetName: String,
        val absorbedName: String,
    ) : RssGroupRenameEvent
}
