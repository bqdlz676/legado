package io.legado.app.ui.config.b3

import io.legado.app.R

/**
 * B3 设置页 · 基线孤儿入口直达目标登记（纯 JVM 映射表，无 Compose / Android 容器依赖）。
 *
 * 背景：基线 032f2a2154 审计判定下列组件「无入口行 / 无挂载 / Manifest 未注册」，旧唯
 * 一启动链落在已与新壳脱钩的 `MyInkFragment` 上，用户在 App 内点不到。本登记把每条
 * 孤儿入口的目标全限定名、Intent extra 约定与文案资源固定成纯映射表，设置页分组行工厂
 * [b3OrphanRows] 按本表装配，点击经 [launchOrphanEntry] 拉起已注册宿主 Activity（或既有
 * inspector 弹层）。新增孤儿入口时在此追加条目，不在页面内联散点注册；目标类名必须与
 * Manifest 注册全限定名一致。
 */
enum class B3OrphanEntry(
    /** 稳定条目 id（行稳定键 / 单测反查用，只增不改）。 */
    val id: String,
    /** 行标题字符串资源。 */
    val titleRes: Int,
    /** 行摘要字符串资源。 */
    val summaryRes: Int,
    /** 搜索别名：标题 / 说明之外的英文词、旧面板名，供搜索兜底命中。 */
    val keywords: List<String>,
    /** 目标宿主 Activity（或 inspector 弹层 Composable）全限定名。 */
    val targetFqn: String,
    /** 启动目标分类：Activity 直达宿主；SHEET 走既有 inspector 弹层槽位。 */
    val kind: B3OrphanKind,
    /** Intent extra 键；SHEET / 无 extra 入口为 null。 */
    val extraKey: String?,
    /** Intent extra 取值；extraKey 为 null 时为 null。 */
    val extraValue: String?,
) {
    /** 星等外观对照（core `AstromarkHost`：星等 → 半径 / 透明度 / 可见性档）。 */
    ASTRO_MARK(
        "astro_mark",
        R.string.orphan_astro_mark_title,
        R.string.orphan_astro_mark_summary,
        listOf("astro", "star", "星等", "astromark", "星图"),
        "io.legado.app.ui.map.inspect.AstroInspectHostActivity",
        B3OrphanKind.ACTIVITY,
        "inspect_target",
        "mark",
    ),

    /** 战损推演（core `BattlelossHost`：兰彻斯特平方律余量对照）。 */
    ASTRO_LOSS(
        "astro_loss",
        R.string.orphan_astro_loss_title,
        R.string.orphan_astro_loss_summary,
        listOf("battleloss", "loss", "战损", "推演", "平方律"),
        "io.legado.app.ui.map.inspect.AstroInspectHostActivity",
        B3OrphanKind.ACTIVITY,
        "inspect_target",
        "loss",
    ),

    /** 战功榜（core `BattlerankHost`：加权排序、同分破平、上限 32 行对照）。 */
    ASTRO_RANK(
        "astro_rank",
        R.string.orphan_astro_rank_title,
        R.string.orphan_astro_rank_summary,
        listOf("battlerank", "rank", "战功", "排行", "战功榜"),
        "io.legado.app.ui.map.inspect.AstroInspectHostActivity",
        B3OrphanKind.ACTIVITY,
        "inspect_target",
        "rank",
    ),

    /** 编年事件时间轴（core `ChronoscanHost`：事件按年升序排布、缺年落末尾）。 */
    CHRONICLE_EVENT(
        "chronicle_event",
        R.string.orphan_chronicle_event_title,
        R.string.orphan_chronicle_event_summary,
        listOf("chronicle", "编年", "谶兆", "时间轴", "天象"),
        "io.legado.app.ui.map.chronicle.ChronicleHostActivity",
        B3OrphanKind.ACTIVITY,
        "chronicle_target",
        "chronicle",
    ),

    /** 谶兆异象识别（core `OmenreadHost`：征兆词命中、类别与可信度分）。 */
    CHRONICLE_OMEN(
        "chronicle_omen",
        R.string.orphan_chronicle_omen_title,
        R.string.orphan_chronicle_omen_summary,
        listOf("omen", "谶兆", "异象", "征兆", "命中"),
        "io.legado.app.ui.map.chronicle.ChronicleHostActivity",
        B3OrphanKind.ACTIVITY,
        "chronicle_target",
        "omen",
    ),

    /** 墨卡托投影正反算（core `MercprojHost`：经纬 ↔ 世界像素）。 */
    PROJ_PROJECT(
        "proj_project",
        R.string.orphan_proj_project_title,
        R.string.orphan_proj_project_summary,
        listOf("mercproj", "proj", "投影", "换算", "经纬"),
        "io.legado.app.ui.map.projroute.ProjRouteHostActivity",
        B3OrphanKind.ACTIVITY,
        "projroute_target",
        "proj",
    ),

    /** 巡游航点路径（core `MapRouteHost`：归一化航点成线、游标前进与缩放钳制）。 */
    PROJ_ROUTE(
        "proj_route",
        R.string.orphan_proj_route_title,
        R.string.orphan_proj_route_summary,
        listOf("maproute", "route", "巡游", "航点", "路径"),
        "io.legado.app.ui.map.projroute.ProjRouteHostActivity",
        B3OrphanKind.ACTIVITY,
        "projroute_target",
        "route",
    ),

    /** 装帧规格展览（core 皮肤装饰几何 Host 只读对照：回纹 / 烫银 / 装订 / 拱架）。 */
    SPEC_BOOK(
        "spec_book",
        R.string.orphan_spec_book_title,
        R.string.orphan_spec_book_summary,
        listOf("spec", "装帧", "规格", "皮肤", "装饰"),
        "io.legado.app.ui.skin.spec.SpecBookHostActivity",
        B3OrphanKind.ACTIVITY,
        null,
        null,
    ),

    /** 战役回放独立页（回放导演 + 棋子 / 箭头 / 交战效果完整推演链；种子长平之战）。 */
    REPLAY(
        "replay",
        R.string.orphan_replay_title,
        R.string.orphan_replay_summary,
        listOf("replay", "回放", "战役", "推演", "长平"),
        "io.legado.app.ui.map.replay.ReplayActivity",
        B3OrphanKind.ACTIVITY,
        null,
        null,
    ),

    /** 旧设置壳宿主（按 `configTag` 路由分区；基线唯一启动点脱钩后由此直达）。 */
    CONFIG(
        "config",
        R.string.orphan_config_title,
        R.string.orphan_config_summary,
        listOf("config", "设置", "其他", "偏好", "壳"),
        "io.legado.app.ui.config.ConfigActivity",
        B3OrphanKind.ACTIVITY,
        "configTag",
        "otherConfig",
    ),

    /** 对比度自检弹层（core `skincontrast`：前景 / 背景灰度与 WCAG 门槛对照）。 */
    INSPECT_CONTRAST(
        "inspect_contrast",
        R.string.orphan_inspect_contrast_title,
        R.string.orphan_inspect_contrast_summary,
        listOf("contrast", "对比度", "wcag", "自检", "高亮"),
        "io.legado.app.ui.config.inspector.ContrastCheckSheet",
        B3OrphanKind.SHEET,
        null,
        null,
    ),

    /** 夜间遮罩合成预览弹层（core `dimmask`：系统亮度 × 遮罩并联合成预览）。 */
    INSPECT_DIMMASK(
        "inspect_dimmask",
        R.string.orphan_inspect_dimmask_title,
        R.string.orphan_inspect_dimmask_summary,
        listOf("dimmask", "遮罩", "夜间", "亮度", "合成"),
        "io.legado.app.ui.config.inspector.DimmaskPreviewSheet",
        B3OrphanKind.SHEET,
        null,
        null,
    ),

    /** 字号分级 / 每行字数预览弹层（core `fontsize`：屏宽 × 字号档位折算）。 */
    INSPECT_FONTSIZE(
        "inspect_fontsize",
        R.string.orphan_inspect_fontsize_title,
        R.string.orphan_inspect_fontsize_summary,
        listOf("fontsize", "字号", "每行字数", "档位", "预览"),
        "io.legado.app.ui.config.inspector.FontsizeLadderSheet",
        B3OrphanKind.SHEET,
        null,
        null,
    );

    companion object {
        /** 全部登记条目（稳定顺序与声明顺序一致）。 */
        val entries: List<B3OrphanEntry> get() = values().toList()

        /** 按 id 反查条目；未知 / 空白 id 返回 null，不在路由层猜默认入口。 */
        fun byId(id: String?): B3OrphanEntry? =
            entries.firstOrNull { it.id == id?.trim() }
    }
}

/** 孤儿入口目标分类：ACTIVITY 直达宿主 Activity；SHEET 挂既有 inspector 弹层槽位。 */
enum class B3OrphanKind {
    ACTIVITY,
    SHEET,
}
