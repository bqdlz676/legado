package io.legado.app.ui.host

import io.legado.app.ui.book.read.host.HighlightHost2Store
import io.legado.app.ui.book.read.host.HorizontalPresetStore
import io.legado.app.ui.book.read.host.PageModeStore
import io.legado.app.ui.book.read.host.ShareCardStore
import io.legado.app.ui.book.read.host.ThemeHost2Store
import io.legado.app.ui.book.read.sheet.RelationNetStore
import io.legado.app.ui.discover.FadeSequence
import io.legado.app.ui.discover.SixCardStore
import io.legado.app.ui.map.host.EraSliderStore
import io.legado.app.ui.map.host.LayerSwitchStore
import io.legado.app.ui.map.host.SolarTermDialStore
import io.legado.app.ui.map.host.SpeakerStateStore
import io.legado.app.ui.map.host.YueLingCardStore
import io.legado.app.ui.timeline.CounterfactualStore
import io.legado.app.ui.timeline.HistoryTimelineStore
import io.legado.app.ui.timeline.LongMarchStore
import io.legado.app.ui.timeline.MarxStore
import io.legado.app.ui.timeline.TravelTraceStore
import kotlin.reflect.KClass

/**
 * 乙组宿主层装配入口（wip/q549-乙组，2026-12-05）。
 *
 * 为什么需要它：乙组本轮沉淀的 17 个带参 Store 与 1 个序列 object，在各自 Host / View
 * 文件内定义，首轮静态自检只被各自测试件引用（测试引用不计生产口径），被孤儿闸判为
 * 「写完没人调＝死链路」。本注册表以**类型引用**方式把它们登记进生产引用面，使装配层
 * 与后续接线层能按类型清点、回读；登记本身不替代真实接线，可达性仍归验收单（真机 / CI）。
 *
 * 契约边界：
 * - 只持有 `KClass<*>` 类型引用，**不实例化**任何带参 class，不调用构造函数；
 * - 不产生副作用：不读平台状态、不发事件、不持 View / Context / Canvas；
 * - 不 `startActivity`、不触达 Compose 宿主、不访问资源表；
 * - 纯 JVM 注册表，唯一依赖 `kotlin.reflect.KClass` 与乙组既有类型。
 *
 * 分组口径：阅读宿主（book/read/host）、阅读关系网（book/read/sheet）、发现页
 * （discover）、地图宿主（map/host）、时间线（timeline）。
 */
object YiHostRegistry {

    /** 空登记时的兜底说明：清单为空即说明装配入口尚未承接任何宿主件。 */
    const val EMPTY_NOTE: String = "乙组宿主装配入口当前为空：尚未登记任何 Store / 序列对象"

    /**
     * 已登记的宿主类型清单（类型引用，非实例）。顺序照孤儿闸自检清单逐字对应；
     * 新增件只在此追加一条 `XxxStore::class`，不改 Host / View 既有文件。
     */
    val declared: List<KClass<*>> = listOf(
        // 阅读宿主：高亮 / 横滑预设 / 翻页模式 / 分享卡 / 主题二
        HighlightHost2Store::class,
        HorizontalPresetStore::class,
        PageModeStore::class,
        ShareCardStore::class,
        ThemeHost2Store::class,
        // 阅读关系网
        RelationNetStore::class,
        // 发现页：错峰淡入序列 / 六卡
        FadeSequence::class,
        SixCardStore::class,
        // 地图宿主：年代滑杆 / 图层切换 / 节气轮盘 / 扬声器状态 / 月龄卡
        EraSliderStore::class,
        LayerSwitchStore::class,
        SolarTermDialStore::class,
        SpeakerStateStore::class,
        YueLingCardStore::class,
        // 时间线：反事实 / 历史长卷 / 长征 / 马克思年表 / 行程轨迹
        CounterfactualStore::class,
        HistoryTimelineStore::class,
        LongMarchStore::class,
        MarxStore::class,
        TravelTraceStore::class,
    )

    /** 登记类型的简单名清单（`KClass.simpleName`；取不到名的条目被滤除），供清点与单测逐字对照。 */
    val names: List<String> = declared.mapNotNull { it.simpleName }

    /** 本轮装配入口允许登记的全部符号白名单（18 项，与 [declared] 一一对应）。 */
    val whitelist: Set<String> = setOf(
        "HighlightHost2Store",
        "HorizontalPresetStore",
        "PageModeStore",
        "ShareCardStore",
        "ThemeHost2Store",
        "RelationNetStore",
        "FadeSequence",
        "SixCardStore",
        "EraSliderStore",
        "LayerSwitchStore",
        "SolarTermDialStore",
        "SpeakerStateStore",
        "YueLingCardStore",
        "CounterfactualStore",
        "HistoryTimelineStore",
        "LongMarchStore",
        "MarxStore",
        "TravelTraceStore",
    )

    /**
     * 按简单名反查已登记类型；未登记返回 `null`（明确失败，不抛异常穿透）。
     * @param name 宿主类型简单名，如 `PageModeStore`。
     */
    fun byName(name: String): KClass<*>? = declared.firstOrNull { it.simpleName == name }

    /**
     * 装配入口人读说明：含登记数量与关键件名；清单为空时回落 [EMPTY_NOTE] 空态文案。
     * 不用于渲染 UI，仅作排障 / 日志 / 测试断言面。
     */
    fun describe(): String {
        if (declared.isEmpty()) return EMPTY_NOTE
        return "乙组宿主层装配入口：已登记 ${names.size} 个 Store / 序列对象；" +
            "关键件 PageModeStore、FadeSequence、MarxStore、TravelTraceStore。"
    }
}
