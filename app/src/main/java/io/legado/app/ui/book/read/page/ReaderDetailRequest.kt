package io.legado.app.ui.book.read.page

/**
 * 点字详情入口类型（B1 接线）。
 *
 * 对齐旧底部弹窗四工厂：字（char）/ 人物（person）/ 纪年（year）/ 地名（place）；
 * 典故词入口归入 [CHAR] 形态（词义 + 出处）。枚举只做分派标签，不持有视图类型。
 * [UNRESOLVED] 为「待考」入口：主表未命中、离线台账在池的词条，档案卡口径见
 * `ui/book/read/ink/UnresolvedSheetSections.kt`。
 */
enum class ReaderDetailKind {
    /** 单字 / 典故词：字义、说文、用例、词组。 */
    CHAR,

    /** 人名：本段行为、同场人物、时间轴、档案、同名候选。 */
    PERSON,

    /** 纪年 / 干支：公元对照、干支、距今、多政权对照。 */
    YEAR,

    /** 地名：沿革、古今对照、同名候选。 */
    PLACE,

    /** 待考：主表未命中、未解台账在池条目；缺口 / 已试源 / 候选源 / 留痕分区。 */
    UNRESOLVED,
}

/**
 * 点字详情请求（纯数据，平台无关层）。
 *
 * 〔为什么 View 只发请求、不弹弹窗〕
 * ContentTextView 是自定义 View；旧实现直接在触摸回调里取 FragmentManager 弹
 * Material `BottomSheetDialogFragment` 旧弹窗，返回时阅读页重建、位置丢失。
 * B1 接线后：View 层只把命中结果打包成本请求，经 `ContentTextView.CallBack.openReaderSheet`
 * 抛给宿主 Compose 层，由统一自绘 `InkHalfSheet` 覆盖层渲染；View 内不再持有任何
 * Dialog / Fragment 引用。请求对象不读写宿主滚动 / 选中 / 高亮状态，Sheet 只读不改。
 *
 * @param kind 入口类型，覆盖层按此分派人物 / 纪年 / 字词 / 地名 / 待考五套标题与分区。
 * @param token 原文字段：单字、人名、地名、纪年标题（如「鲁隐公元年」）或待考词条。
 * @param year 纪年入口锚定年份；非纪年入口为 null。旧纪年工厂里的
 *             `ContextAnchor.setYear` 副作用由调用方在发请求前保持，本对象不碰时空总线。
 * @param excerpt 人物入口的本段摘录（旧 person 工厂 `excerpt` 口径，截断由采集方负责）。
 * @param detail 气泡阶段已采集的释义 / 小传 / 纪年对照 / 地名沿革正文，空串由覆盖层兜底。
 * @param source 出处标注（如 CBDB 编号 / 《说文解字》版本）；空串不渲染脚注。
 * @param placeOthers 地名同名候选列表；其余入口为空。
 * @param personId 人物入口档案稳定主键；未解析到档案为 null，装配层回退 [token] 称呼查档。
 *                 既有调用方只传称呼（别名 / 字 / 号可能撞称），无主键可填，默认 null 不破坏旧路径。
 * @param bookId 当前阅读书标识（bookUrl）；人物时间轴按当前书过滤出场，空则跨书保留。
 * @param chapterId 当前章标识；预留定位用，现装配层不消费。
 * @param ledgerId 待考入口：台账条目稳定主键（entry id）；其余入口为 null。
 * @param terminalState 待考入口：终态角标，取 core `TerminalState` 枚举名
 *                 （RESOLVED / UNREACHABLE / EXHAUSTED / EXEMPT / NOISE）；解析不到为 null。
 * @param missingFields 待考入口：待补缺口原文（缺朝代 / 生卒旁证等）；空串不渲染缺口段。
 * @param triedSources 待考入口：已试过的源（逐条以 `;` 分隔）；空串不渲染已试源段。
 * @param nextSources 待考入口：候选源（下一步，逐条以 `;` 分隔）；空串不渲染候选源段。
 * @param note 待考入口：备注书证 / 留痕说明；空串不渲染备注段。
 * @param attempts 待考入口：已尝试轮次；无载为 null。
 * @param lastAttempt 待考入口：最近尝试时间（UTC 原文）；无载为 null。
 * @param status 待考入口：现行状态（NEW / SOLVED-CANDIDATE 等台账原状态串）；无载为 null。
 */
data class ReaderDetailRequest(
    val kind: ReaderDetailKind,
    val token: String,
    val year: Int? = null,
    val excerpt: String = "",
    val detail: String = "",
    val source: String = "",
    val placeOthers: List<String> = emptyList(),
    val personId: String? = null,
    val bookId: String? = null,
    val chapterId: String? = null,
    val ledgerId: String? = null,
    val terminalState: String? = null,
    val missingFields: String? = null,
    val triedSources: String? = null,
    val nextSources: String? = null,
    val note: String? = null,
    val attempts: Int? = null,
    val lastAttempt: String? = null,
    val status: String? = null,
)
