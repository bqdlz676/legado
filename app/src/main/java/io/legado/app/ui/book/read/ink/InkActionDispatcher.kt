package io.legado.app.ui.book.read.ink

import android.content.Context
import android.content.Intent
import io.legado.app.help.artifact.closure.CosmoTermClosure
import io.legado.app.help.artifact.closure.DeityClosure
import io.legado.app.help.artifact.registry.ArtifactRegistry
import io.legado.app.help.bubble.contract.Action
import io.legado.app.help.chrono.ContextAnchor
import io.legado.app.ui.main.PersonDetailActivity
import io.legado.app.ui.main.PlaceMapActivity
import io.legado.app.ui.main.RelationActivity
import io.legado.app.ui.main.library.ArtifactDetailActivity
import io.legado.app.ui.map.globe.host.GlobeActivity

/**
 * 气泡动作分发层（切片-02 §1 Action 冻结五子类；模块契约 §2 气泡契约）。
 *
 * 职责边界：本层只做「动作 → 目标页 / 卡片」的路由与 Intent 装配；
 * 目标页内部的数据加载、消歧、渲染由各页自己负责，本层不复制其逻辑。
 * 未接通的动作 [route] 返回 null，气泡侧 chip 据此置灰不可点，不呈现为可点击。
 *
 * 动作契约口径（Q-584 收束后）：`Action` 唯一声明在 `help.bubble.contract` 包，五子类
 * OpenMap / OpenPerson / OpenTimeline / OpenRelation / OpenArtifact，此后不再增删；
 * 本层 [route] / [canDispatch] / [dispatch] 与这一套签名对齐，不再保留第二套类型缝。
 * OpenArtifact 已接通名物图鉴宿主 [ArtifactDetailActivity]，路由不再返 null，chip 可点。
 *
 * 不变式（归位口径，B4-05）：
 *  - 唯一出口：拉起目标页的 `startActivity` 全仓只经 [dispatch] 一处；[route] /
 *    [canDispatch] 是纯判定，不碰 Context、不做副作用；
 *    [buildIntent] 仅为静态走查与单测核对 extra 键的内部接缝；
 *  - Action 动作集合冻结不增删（A5）；未接通 / 拉起失败均回 false，调用方不做兜底跳转；
 *  - 本对象为无状态路由表，不持有 Context / Activity 缓存，Context 由每次调用入参传入。
 *
 * 路由口径（五子类穷尽分支，不许增删 Action）：
 *  - [Action.OpenMap]      → 古今地图 [PlaceMapActivity]；地名优先取 placeName，缺省回退 placeId；
 *                            年代取共享锚点 [ContextAnchor] 当前年，供地图选朝代图层。
 *  - [Action.OpenPerson]   → 人物档案 [PersonDetailActivity]；personId 随 extra 透传（页面暂按名检索）；
 *                            文本所处年代（锚点公元年 + 朝代 / 干支标签）一并透传，页面显示「所处年代」。
 *  - [Action.OpenRelation] → 人物关系图 [RelationActivity]；图由页面按当前书正文抽取；姓名随
 *                            extra 透传用于立为中心；锚点年代随 extra 透传，供图页标注所处年代，
 *                            并在点节点进详情时继续带下。
 *  - [Action.OpenTimeline] → 纪年时间轴 [InkTimelineActivity]；year 为公元年（负数为公元前），label 作轴标题。
 *  - [Action.OpenArtifact] → 名物图鉴 [ArtifactDetailActivity]；artifactId 直达条目详情，
 *                            type 归一到登记 id 预选类目；未登记 type 原样透传，页面侧兜底不串类。
 *
 * 「联网检索 / 加入生字本」不是导航动作，由 BubbleContent.allowWebSearch /
 * allowNotebook 标志位驱动，走壳层 onFallback 通道，不进本分发层。
 */
object InkActionDispatcher {

    /**
     * 动作 → 路由映射（纯函数，可单测）。五子类显式穷尽，不用 `else` 吞掉未知子类；
     * 将来冻结契约新增 / 删除子类时，本 `when` 必须在编译期暴露缺口。
     * @param anchor 共享时空锚点；取其当前年供地图选图层。
     * @return 目标路由；null = 本动作暂无接通消费方，UI 应禁用对应按钮。
     */
    fun route(action: Action, anchor: ContextAnchor): InkRoute? = when (action) {
        is Action.OpenMap -> InkRoute.Map(
            placeName = action.placeName?.takeIf { it.isNotBlank() } ?: action.placeId,
            year = anchor.getYear(),
        )

        is Action.OpenPerson -> InkRoute.Person(
            name = action.name,
            personId = action.personId,
            anchorYear = anchor.getYear(),
            anchorLabel = anchor.eraLabel(),
        )

        is Action.OpenRelation -> InkRoute.Relation(
            name = action.name,
            anchorYear = anchor.getYear(),
            anchorLabel = anchor.eraLabel(),
        )

        is Action.OpenTimeline -> InkRoute.Timeline(
            year = action.year,
            label = action.label,
        )

        // 名物图鉴：artifactId 直达条目详情，type（注册表代表 type / 子类型）随路由透传，类目归一在装配层做。
        // 切片-27 §7.4.2：国学词条（节气 / 月令 / 干支 / 星宿 / 五行）OpenArtifact 先走道相闭环
        // [CosmoTermClosure]，命中复用既有 CosmoView 道相分支进 GlobeActivity；未命中回落名物图鉴路由。
        is Action.OpenArtifact -> CosmoTermClosure.route(action.type, action.artifactId)?.let { route ->
            InkRoute.CosmoView(
                deityId = "",
                phase = route.phase,
                lat = route.lat,
                lng = route.lng,
                direction = route.anchorKey,
                wuxing = route.wuxing,
                yueLingMonth = route.yueLingMonth,
            )
        } ?: InkRoute.Artifact(
            artifactId = action.artifactId,
            type = action.type,
        )
    }

    /** 该动作是否已有真实消费方；气泡 chip 启用 / 置灰据此判定。 */
    fun canDispatch(action: Action, anchor: ContextAnchor = ContextAnchor): Boolean =
        route(action, anchor) != null

    /**
     * 道相反跳路由（§9.2）：神仙卡「观」仅对闭环十条（18–27）可反跳道相；
     * 非闭环 / 查不到返回 null，卡面不出死按钮。纯判定，不碰 Context、不做副作用。
     */
    fun routeCosmo(deityId: String, anchor: ContextAnchor = ContextAnchor): InkRoute.CosmoView? =
        DeityClosure.viewRouteForId(deityId)?.let { route ->
            InkRoute.CosmoView(
                deityId = route.deityId,
                phase = route.phase,
                lat = route.anchor.lat,
                lng = route.anchor.lng,
                direction = route.direction,
                wuxing = route.wuxing,
                yueLingMonth = route.yueLingMonth,
            )
        }

    /**
     * 分发道相反跳：接通则拉起 [GlobeActivity] 并返回 true；未接通返回 false，
     * 调用方不做兜底跳转。拉起失败（目标页缺失 / 进程受限等）不崩，回 false。
     */
    fun dispatchCosmo(deityId: String, context: Context, anchor: ContextAnchor): Boolean {
        val route = routeCosmo(deityId, anchor) ?: return false
        return runCatching { context.startActivity(buildIntent(context, route)) }.isSuccess
    }

    /**
     * 分发动作（冻结集成签名）。接通则拉起目标页并返回 true；未接通返回 false，
     * 调用方不应再做兜底跳转。拉起失败（目标页缺失 / 进程受限等极端情况）不崩，回 false。
     *
     * 选中即回写共享锚点：纪年动作确认年代（用户主动确认，最高优先级）；人物 / 地名 /
     * 关系中心把实体主键与展示名登记进 [ContextAnchor]，供地图选层、关系图立心、
     * 同名消歧续接。写入发生在拉起目标页之前：动作一经点选即代表用户确认，
     * 不因目标页拉起失败而丢锚点。
     */
    fun dispatch(action: Action, context: Context, anchor: ContextAnchor): Boolean {
        val route = route(action, anchor) ?: return false
        applyAnchor(action, anchor)
        val intent = buildIntent(context, route)
        return runCatching { context.startActivity(intent) }.isSuccess
    }

    /** 动作 → 共享锚点回写（纯总线状态，不碰 Context / 目标页）。 */
    private fun applyAnchor(action: Action, anchor: ContextAnchor) = when (action) {
        // 纪年确认：公元年（负 = 公元前）写入最高优先级年代锚点；当前所属国保留不覆盖。
        is Action.OpenTimeline -> anchor.setYear(action.year)
        // 人物：登记主键（可空，仅按名检索时为空）与本名。
        is Action.OpenPerson -> anchor.selectEntity(
            kind = "person",
            id = action.personId.orEmpty(),
            name = action.name,
        )
        // 关系中心：以姓名立心，无档案主键。
        is Action.OpenRelation -> anchor.selectEntity(kind = "relation", id = "", name = action.name)
        // 地名：主键取 placeId，展示名缺省回退主键。
        is Action.OpenMap -> anchor.selectEntity(
            kind = "place",
            id = action.placeId,
            name = action.placeName?.takeIf { it.isNotBlank() } ?: action.placeId,
        )
        // 名物：契约动作只带主键与类别 type，不带展示名；锚点总线现有 person/place/relation 三类读者，
        // artifact 暂无地图选层 / 关系立心之类的续接语义，且 selectEntity 空名会清场，故不回写锚点。
        is Action.OpenArtifact -> Unit
    }

    /** 路由 → Intent 装配（单独拆出便于静态走查与单测核对 extra 键）。 */
    internal fun buildIntent(context: Context, route: InkRoute): Intent = when (route) {
        is InkRoute.Map -> Intent(context, PlaceMapActivity::class.java).apply {
            putExtra("name", route.placeName)
            route.year?.let { putExtra("year", it) }
        }

        is InkRoute.Person -> Intent(context, PersonDetailActivity::class.java).apply {
            putExtra("name", route.name)
            route.personId?.let { putExtra("personId", it) }
            route.anchorYear?.let { putExtra("anchorYear", it) }
            route.anchorLabel?.takeIf { it.isNotBlank() }?.let { putExtra("anchorLabel", it) }
        }

        is InkRoute.Relation -> Intent(context, RelationActivity::class.java).apply {
            // 姓名随 extra 透传：人物气泡进关系图即立为该人物中心（Activity 按 key "name" 读取）。
            putExtra("name", route.name)
            route.anchorYear?.let { putExtra("anchorYear", it) }
            route.anchorLabel?.takeIf { it.isNotBlank() }?.let { putExtra("anchorLabel", it) }
        }

        is InkRoute.Timeline -> Intent(context, InkTimelineActivity::class.java).apply {
            putExtra("year", route.year)
            route.label?.let { putExtra("label", it) }
        }

        is InkRoute.Artifact -> Intent(context, ArtifactDetailActivity::class.java).apply {
            putExtra(ArtifactDetailActivity.EXTRA_ARTIFACT_ID, route.artifactId)
            // type 为注册表代表 type / 子类型（如 star → astronomy、mountain → landscape）：
            // 归一到登记 id 预选类目；注册表查不到时原样透传，由详情页兜底，不硬造 extra 键。
            val registrationId = ArtifactRegistry.byType(route.type)?.id ?: route.type
            if (registrationId.isNotBlank()) {
                putExtra(ArtifactDetailActivity.EXTRA_REGISTRATION_ID, registrationId)
            }
        }

        is InkRoute.CosmoView -> Intent(context, GlobeActivity::class.java).apply {
            putExtra("phase", route.phase)
            putExtra("deityId", route.deityId)
            route.direction?.let { putExtra("cosmoAnchor", it) }
        }
    }
}

/**
 * 分发层中间路由模型：与具体 Activity 解耦，便于离线 JVM 单测核对映射结果，
 * 不依赖 Android Context 即可断言字段透传与地名 / id 回退口径。
 */
sealed interface InkRoute {
    /** 地图：展示名（古名 / 今址）+ 锚点年代。 */
    data class Map(val placeName: String, val year: Int?) : InkRoute

    /** 人物：本名 + 可选人物主键 + 文本所处年代锚点（公元年可空；展示标签可空）。 */
    data class Person(
        val name: String,
        val personId: String?,
        val anchorYear: Int? = null,
        val anchorLabel: String? = null,
    ) : InkRoute

    /** 关系图：按当前书正文抽取，仅带姓名用于高亮；锚点年代随图页标注并下传详情。 */
    data class Relation(
        val name: String,
        val anchorYear: Int? = null,
        val anchorLabel: String? = null,
    ) : InkRoute

    /** 纪年时间轴：公元年（负 = 公元前）+ 可选轴标题。 */
    data class Timeline(val year: Int, val label: String?) : InkRoute

    /** 名物图鉴：条目主键 + 类别 type（注册表代表 type / 子类型；装配层归一到登记 id）。 */
    data class Artifact(val artifactId: String, val type: String) : InkRoute

    /**
     * 道相反跳：定位既有五方锚点 / 月令月；lat/lng 为锚点示意坐标，
     * 中央组（黄帝 / 后土）即中原 34N/112E，不造第六锚点。
     */
    data class CosmoView(
        val deityId: String,
        val phase: String,
        val lat: Double,
        val lng: Double,
        val direction: String?,
        val wuxing: String?,
        val yueLingMonth: String?,
    ) : InkRoute
}
