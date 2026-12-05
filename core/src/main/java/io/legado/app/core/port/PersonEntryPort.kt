package io.legado.app.core.port

/**
 * FU-264 人物入口端口（core 纯 JVM 接缝；接口只给签名与契约，零实现）。
 *
 * 为什么需要它：点一个人物称呼后，落点可能是「先列同名候选再进详情」，也可能是「唯一归属
 * 直接进详情」。旧路径容易默认取头名直接跳详情，同名多人时误判一人会顺着关系图污染连线与
 * 出场统计。本端口把「称呼 → 入口决策」抽象出去：唯一归属给 [EntryRoute.DETAIL] 并附生卒
 * 快照；同名多人 / 线索不足必须走 [EntryRoute.LIST] 全量候选分支，禁止在端口内静默取第一个。
 *
 * 消费既有端口（不改其签名，R3）：
 *  - [NameGroupPort]（FU-121）：按名字给出同名候选分组，[NameGroupResult.ambiguous]
 *    标记分组不确定；候选清单见 [PersonRef]。
 *  - [PersonLifePort]（FU-119）：唯一归属后按人物 id 取生卒区间 [LifeSpan]；无载为 null。
 *
 * 编排锚点（开写前 grep 命中的既有真实件；本端口只做入口决策出口，禁重写被调实现）：
 *  - `app/src/main/java/io/legado/app/ui/book/read/ink/InkActionDispatcher.kt:129`
 *    `is InkRoute.Person -> Intent(context, PersonDetailActivity::class.java)` ——
 *    现状人物动作直拉详情页，无同名列表分支。
 *  - `app/src/main/java/io/legado/app/help/person/PersonDirectory.kt:72`
 *    `fun candidatesOf(raw: String): List<PersonProfile>` —— 同名档案候选目录。
 *  - `app/src/main/java/io/legado/app/ui/main/PersonDetailActivity.kt:602`
 *    `Intent(this, PersonDetailActivity::class.java).putExtra("name", display)` ——
 *    同 Activity 列表行进详情既有跳转通道。
 *
 * 分工边界（R5 查重留痕）：[SearchEntryPort]（FU-224）是检索入口、[NoteEntryPort]
 * （FU-216）是批注入口，域不同；本端口只做人物称呼的入口分支决策。消歧打分归 core/person
 * 域既有件，本层不补第二套规则。
 *
 * 口径：
 *  - 分组 `ambiguous=true` 或候选多于一人 → [EntryRoute.LIST]，候选全量保留，不带生卒。
 *  - 候选恰好一人 → [EntryRoute.DETAIL]，候选清单只含该人；生卒由 [PersonLifePort] 口径
 *    查出，查无仍为 [EntryRoute.DETAIL]，[PersonEntryDecision.life] 置 null，不猜约数。
 *  - 空白称呼 / 无候选 → [EntryRoute.LIST] 空清单，不抛异常穿透。
 *
 * 零平台包 / ui 包依赖：本文件不引用 `android.*` 与 `io.legado.app.ui.*`。
 */
interface PersonEntryPort {

    /**
     * 按称呼给出人物入口决策。
     *
     * @param name 待入称呼；空白串按无候选处理，返回 [EntryRoute.LIST] 空清单。
     * @return 入口决策；[PersonEntryDecision.route] 为分支，[PersonEntryDecision.candidates]
     *   为候选全量清单，[PersonEntryDecision.life] 仅详情分支可能非空。
     */
    fun enter(name: String): PersonEntryDecision
}

/** 入口分支封闭集合：先列候选 / 直接进详情，禁上层另造第三类落点。 */
enum class EntryRoute {
    /** 先列全部同名候选；禁止默认进入首条详情。 */
    LIST,

    /** 唯一归属，直接进详情。 */
    DETAIL,
}

/**
 * 人物入口决策（不可变纯数据，不携平台句柄）。
 *
 * @param route 入口分支；见 [EntryRoute]。
 * @param candidates 候选全量清单；LIST 分支全量保留，DETAIL 分支只含唯一归属。
 * @param life 生卒区间；仅 DETAIL 分支可能非空，LIST 分支恒为 `null`；无载不猜约数。
 */
data class PersonEntryDecision(
    val route: EntryRoute,
    val candidates: List<PersonRef>,
    val life: LifeSpan?,
)

/**
 * 入口分支纯规则（core 纯 JVM，无 IO / 无平台句柄）。供端口假件与适配器共用同一套口径。
 */
object PersonEntryRules {

    /**
     * 按分组结论与生卒查询推演入口决策。
     *
     * @param name 待入称呼；空白返回 LIST 空清单。
     * @param group 同名分组结论；`ambiguous=true` 或候选多于一人走 LIST 全量保留。
     * @param lifeOf 唯一归属后生卒查询注入；入参人物 id，无载返回 null。
     */
    fun decide(
        name: String,
        group: NameGroupResult,
        lifeOf: (String) -> LifeSpan?,
    ): PersonEntryDecision {
        if (name.isBlank()) {
            return PersonEntryDecision(EntryRoute.LIST, emptyList(), null)
        }
        if (group.ambiguous || group.candidates.size != 1) {
            return PersonEntryDecision(EntryRoute.LIST, group.candidates, null)
        }
        val sole = group.candidates.first()
        return PersonEntryDecision(EntryRoute.DETAIL, listOf(sole), lifeOf(sole.id))
    }
}
