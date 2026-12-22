package io.legado.app.ui.config.b3

import io.legado.app.constant.PreferKey
import io.legado.app.ui.card.CardTextFit
import io.legado.app.ui.config.backuptool.BackupToolRoute
import io.legado.app.ui.config.configPreferenceMatches
import io.legado.app.ui.config.diag.DiagnosticPanelRoute
import io.legado.app.ui.config.readercore.ReaderCorePanelRoute

/**
 * B3 设置页 · 行模型（纯 JVM，零 Android / Compose 依赖，便于单测断言结构）。
 *
 * 设计口径（切片-03 / 切片-25）：分组标题 14sp 石青色；行高 48dp；云灰细线分隔，
 * 不套 Material 卡片；开关 spring 弹动；列表项点击 120ms 朱砂反馈。行视觉一律收口到
 * [io.legado.app.ui.card.SettingRowCard] 实例卡，本模型只持有数据与动作契约，不写 UI 编排。
 *
 * 与旧 `settings/SettingModels.kt` 的关系：旧半成品属 F-73 冻结档，本模型是 B3 新链路的
 * 行口径；搜索匹配仍委托顶层 [configPreferenceMatches] 单一纯函数，不另造第二套规则（R19）。
 */

/** 设置行密封类型。 */
sealed interface B3Row

/**
 * 开关行：[key] 对应 SharedPreferences 布尔键；[def] 为缺省值。
 *
 * @param keywords 搜索别名：标题 / 说明之外的英文词、旧偏好名等，供搜索兜底命中。
 * @param onChange 开关落盘后的副作用回调；落盘由渲染层统一完成。
 */
data class B3SwitchRow(
    val key: String,
    val title: String,
    val summary: String? = null,
    val def: Boolean = false,
    val keywords: List<String> = emptyList(),
    val onChange: ((Boolean) -> Unit)? = null,
    /**
     * 开启前是否需要二次确认（B-9 高风险开关）：true 时翻到开启先弹确认层，
     * 确认后才落盘；关闭不拦截。仅安全敏感开关（如信任所有证书）置 true。
     */
    val confirmEnable: Boolean = false,
) : B3Row

/**
 * 取值 / 导航行：右侧展示 [summary] 当前值，点击触发 [onClick]。
 *
 * @param danger 危险动作标识；点击先经确认弹层二次拦截，确认后才执行（R18）。
 * @param statusDot 成功状态点；true 时行内值前渲染一枚既有 token 色圆点（云同步成功口径）。
 */
data class B3ValueRow(
    val title: String,
    val summary: String? = null,
    val keywords: List<String> = emptyList(),
    val danger: Boolean = false,
    /** 成功态圆点；缺省 false，既有取值行零视觉变化（仅测试连接成功行置 true）。 */
    val statusDot: Boolean = false,
    val onClick: () -> Unit,
) : B3Row

/**
 * 阅读核心面板导航行：点击打开 [ReaderCorePanelRoute] 对应的 core Host 面板。
 *
 * @param route 面板路由（稳定 id / 标题 / 摘要 / 别名由枚举持有）；注册点断言与面板分发共用。
 * @param onClick 打开面板回调；由设置页宿主挂起 [io.legado.app.ui.config.readercore.ReaderCorePanelHost]。
 */
data class B3PanelRow(
    val route: ReaderCorePanelRoute,
    val title: String,
    val summary: String? = null,
    val keywords: List<String> = emptyList(),
    val onClick: () -> Unit,
) : B3Row

/**
 * 备份与导入工具面板导航行：点击打开 [BackupToolRoute] 对应的 core Host 面板。
 *
 * @param route 面板路由（稳定 id / 标题 / 摘要 / 别名由枚举持有）；注册点断言与面板分发共用。
 * @param onClick 打开面板回调；由设置页宿主挂起 [io.legado.app.ui.config.backuptool.BackupToolPanelHost]。
 */
data class B3BackupToolRow(
    val route: BackupToolRoute,
    val title: String,
    val summary: String? = null,
    val keywords: List<String> = emptyList(),
    val onClick: () -> Unit,
) : B3Row

/**
 * 诊断面板导航行：点击打开 [DiagnosticPanelRoute] 对应的 core Host 只读诊断面板。
 *
 * @param route 面板路由（稳定 id / 标题 / 摘要 / 别名由枚举持有）；注册点断言与面板分发共用。
 * @param onClick 打开面板回调；由设置页宿主挂起 [io.legado.app.ui.config.diag.DiagnosticPanelHost]。
 */
data class B3DiagPanelRow(
    val route: DiagnosticPanelRoute,
    val title: String,
    val summary: String? = null,
    val keywords: List<String> = emptyList(),
    val onClick: () -> Unit,
) : B3Row

/** 只读说明行：不可点，用于同步内容 / 冲突口径 / 预留行位等静态说明。 */
data class B3InfoRow(
    val title: String,
    val summary: String? = null,
    val keywords: List<String> = emptyList(),
) : B3Row

/**
 * 阅读字体预览行：紧随「阅读字体」单选行，按当前档位即时预览一段《左传》竖排文字。
 *
 * @param presetValue 归一化后的落盘值（[b3NormalizeFontPreset] 结果）；预览字体与下载提示据此判定。
 * @param label 当前档位展示文案；未下载档预览回落内置宋体并附首次下载提示。
 * @param keywords 搜索别名：字体 / 预览 / 左传等兜底命中。
 */
data class B3FontPreviewRow(
    val presetValue: String,
    val label: String,
    val keywords: List<String> = emptyList(),
) : B3Row

/** 分组：[title] 为空时不渲染分组标题行（对齐实例卡空标题口径）。 */
data class B3SettingGroup(
    val title: String?,
    val rows: List<B3Row>,
)

/**
 * 单行搜索命中：标题 / 说明 / 关键词任一子串包含，大小写不敏感。
 * 匹配口径完全委托顶层 [configPreferenceMatches]，渲染层不另写大小写 / 空白规则（R19）。
 */
fun B3Row.matchesB3Query(query: String): Boolean = when (this) {
    is B3SwitchRow -> configPreferenceMatches(query, title, summary, keywords)
    is B3ValueRow -> configPreferenceMatches(query, title, summary, keywords)
    is B3PanelRow -> configPreferenceMatches(query, title, summary, keywords)
    is B3BackupToolRow -> configPreferenceMatches(query, title, summary, keywords)
    is B3DiagPanelRow -> configPreferenceMatches(query, title, summary, keywords)
    is B3InfoRow -> configPreferenceMatches(query, title, summary, keywords)
    is B3FontPreviewRow -> configPreferenceMatches(query, label, B3_PREVIEW_EXCERPT, keywords)
}

/**
 * 分组裁剪：空串 / 纯空白 query 零过滤，原分组、原顺序、原可见性全部保留；
 * 非空才按行裁剪，整组无命中则隐藏（R19 现状分支口径）。
 */
fun filterB3Groups(groups: List<B3SettingGroup>, query: String): List<B3SettingGroup> {
    val normalized = query.trim()
    if (normalized.isEmpty()) return groups
    return groups.mapNotNull { group ->
        val rows = group.rows.filter { it.matchesB3Query(normalized) }
        if (rows.isEmpty()) null else group.copy(rows = rows)
    }
}

/** 裁剪后是否仍有可见行；供无命中兜底空态判定，不留白页（R19）。 */
fun b3GroupsHaveMatch(groups: List<B3SettingGroup>, query: String): Boolean =
    filterB3Groups(groups, query).any { it.rows.isNotEmpty() }

/**
 * 档位钳制：[value] 越界时回落 [min] / [max] 边界值（R21 步进盘 min–max 钳制口径）。
 * 纯函数，无 Android 依赖，可直接单测。
 */
fun clampB3Int(value: Int, min: Int, max: Int): Int = when {
    value < min -> min
    value > max -> max
    else -> value
}

/**
 * 布尔坏值回落：SP 中类型不符（Boolean 键被写成 String）时解析失败回落 [def]（P9）。
 * 落盘读取的主路径走 `getBooleanCompat`（try/catch 回落并回写默认值）；本纯函数供
 * 非 Compose 语境与单测复用同一口径，不在页面各自 try-catch 第二份解析。
 */
fun fallbackB3Boolean(raw: Any?, def: Boolean): Boolean =
    (raw as? Boolean) ?: (raw as? String)?.trim()?.toBooleanStrictOrNull() ?: def

/**
 * 整型坏值回落（O-13）：SP 中类型不符（Int 键被写成 String / 其他类型）时解析失败回落 [def]，
 * 不把 ClassCastException 抛到重组线程。纯函数，供桥监听回调与单测复用同一口径。
 */
fun fallbackB3Int(raw: Any?, def: Int): Int =
    (raw as? Int) ?: (raw as? String)?.trim()?.toIntOrNull() ?: def

/**
 * 字符串坏值回落（O-13）：String 去首尾空白后用之，空白串回落 [def]；其余类型回落 [def]。
 */
fun fallbackB3String(raw: Any?, def: String?): String? =
    (raw as? String)?.trim()?.ifBlank { def } ?: def

// ────────────────────────────────────────────────────────────────────────────
// R2 动效单源：行点触反馈回 MotionSpec 单源 PRESS（120ms 朱砂浸染），页面不自造时长 / 刚度裸值。
// ────────────────────────────────────────────────────────────────────────────

/** R2 行点触反馈动效名；对应 MotionSpec.PRESS，单测实调顶层纯函数取时长与弹簧规格。 */
const val B3_PRESS_MOTION: String = "PRESS"

// ────────────────────────────────────────────────────────────────────────────
// R6/R7/R8 音效镜像行：D27 后端落地前只留只读说明位，页面不持有第二份开关布尔。
// ────────────────────────────────────────────────────────────────────────────

/**
 * 音效反馈行口径描述。[readOnly] = 本行是否只能装配为只读说明行；D27 `InkSoundPool`
 * 三态同源状态位（modeStore / currentMode / cycleMode）落地后，本行升级为可点三态行，
 * 点击经音量三态桥循环切态，状态源仍唯一落在 `InkSoundPool`，页面不自存第二份布尔
 * （R7：设置→阅读→底栏三态双向同步）。
 */
data class B3SoundMirrorRow(val readOnly: Boolean, val keywords: List<String>)

/** 音效镜像行静态描述；keywords 与装配行别名一致，供搜索兜底命中与单测谓词复用。 */
val b3SoundMirrorRow: B3SoundMirrorRow = B3SoundMirrorRow(
    readOnly = false,
    keywords = listOf("sound", "音效", "声音", "InkSoundPool"),
)

// ────────────────────────────────────────────────────────────────────────────
// R9 WebDAV 测试连接结果文案（纯映射，动作侧只回 Boolean，文案收口在本函数）。
// ────────────────────────────────────────────────────────────────────────────

/**
 * R9 测试连接结果文案：连上显「已连接」；连不上显失败文案；null = 尚未测试，渲染层落占位空态。
 */
fun b3WebDavTestSummary(ok: Boolean?): String? = when (ok) {
    true -> "已连接"
    false -> "无法连接，检查地址和密码"
    null -> null
}

// ────────────────────────────────────────────────────────────────────────────
// R11 / 切片-03 §5 阅读字体三档：落盘值归一、文案映射、内置与按需下载口径。
// ────────────────────────────────────────────────────────────────────────────

/** 字体预览样文出处：《左传·隐公元年·郑伯克段于鄢》（公版原文）。 */
const val B3_PREVIEW_SOURCE = "《左传·郑伯克段于鄢》"

/** 字体预览样文片段：公版原文，竖排逐字渲染；不混入注音 / 批注。 */
const val B3_PREVIEW_EXCERPT =
    "初，郑武公娶于申，曰武姜。生庄公及共叔段。庄公寤生，惊姜氏，遂恶之。"

/** 预览样文竖分列：按码点切 [charsPerColumn] 字一列；列序即自右向左的阅读次序。纯函数可单测。 */
fun b3PreviewColumns(charsPerColumn: Int = 10): List<String> {
    val units = CardTextFit.units(B3_PREVIEW_EXCERPT)
    return units.chunked(charsPerColumn).map { it.joinToString("") }
}

/**
 * 内置档判定：仅 Noto Serif SC 随 APK 内置；霞鹜文楷、志安瘦金体不在 APK 自带，
 * 首次选择时下载并缓存本地（下载 / 缓存位在宿主桥接层预留，本单不联网取字库）。
 */
fun b3FontPresetBuiltIn(value: String): Boolean = value == b3FontValues.first()

/**
 * 已存档位归一化：命中新落盘值原样返回；空串 / null / 旧占位文案 / 旧字体文件路径 /
 * 未知名一律回落默认内置档。坏值防御：SP 被写成档位之外的字符串时不崩、不落错档。
 *
 * 边界：旧 fontFolder 曾存外部字体文件路径；本函数不做路径回读（正文 typeface 回读缺口
 * 归后续阅读排版批次，本单不捆绑），旧路径统一归一到默认档。
 */
fun b3NormalizeFontPreset(stored: String?): String {
    if (stored.isNullOrBlank()) return b3FontValues.first()
    return b3FontValues.firstOrNull { it == stored.trim() } ?: b3FontValues.first()
}

/** 落盘值 → 展示文案；未知名经归一化回落默认档文案。 */
fun b3FontLabelFor(value: String): String {
    val normalized = b3NormalizeFontPreset(value)
    val index = b3FontValues.indexOf(normalized)
    return b3FontEntries[index]
}

/**
 * 未下载档位的提示文案；内置档返回 null（不提示下载）。
 * 口径：按需下载档首次选择时下载，下载完缓存本地；APK 不自带三款字体。
 */
fun b3FontDownloadHint(value: String): String? =
    if (b3FontPresetBuiltIn(value)) null else "首次选择时下载，下载后缓存本地"

// ────────────────────────────────────────────────────────────────────────────
// R13 备份内容清单与冲突合并口径（原文-03:11-15 / :22）。
// ────────────────────────────────────────────────────────────────────────────

/**
 * 备份内容条目。[landed] = 底层 Backup 清单当前是否已纳入；false 为待备份 / 画板批次落地，
 * 页面文案不得把待纳入项宣称成已备份（文案与动作实现一致，不许只改文案）。
 */
data class B3BackupContent(val title: String, val landed: Boolean)

/** R13 规格四类同步内容；生字本 / 画板批注底层实体与导出分支待备份 / 画板批次落地。 */
val b3BackupContents: List<B3BackupContent> = listOf(
    B3BackupContent("阅读进度", true),
    B3BackupContent("生字本", false),
    B3BackupContent("画板批注", false),
    B3BackupContent("书签高亮", true),
)

/**
 * R13 备份行摘要：已纳入项前置，待纳入项显式标注「待纳入」，避免把未落地项写成已备份。
 */
fun b3BackupSummary(contents: List<B3BackupContent>): String {
    val landed = contents.filter { it.landed }.joinToString(" · ") { it.title }
    val pending = contents.filter { !it.landed }.joinToString(" · ") { it.title }
    return if (pending.isBlank()) landed else "$landed（待纳入：$pending）"
}

/**
 * R13 冲突合并口径：最后修改时间戳晚的覆盖早的；同戳保持本地；不做 diff 合并。
 * 纯函数，恢复侧（备份批次）接入本判定前，供页面契约与单测复用同一口径。
 */
fun b3PickLaterTimestamp(localTs: Long, backupTs: Long): Long =
    if (backupTs > localTs) backupTs else localTs

// ────────────────────────────────────────────────────────────────────────────
// R14 墨水屏模式四项口径（原文-05:39：关动画 / 关粒子 / 关 3D / 黑白灰配色）。
// ────────────────────────────────────────────────────────────────────────────

/**
 * 墨水屏单项描述。[key] 为既有偏好键；[landed] = 本页已有对应开关行。
 */
data class B3EInkOption(val title: String, val key: String?, val landed: Boolean)

/**
 * R14 四项口径，顺序与规格切片-05:39 一致。四键相互独立，任意组合允许出现，不绑定「墨水屏模式」主开关。
 *
 * 键与消费方：
 *  - 关动画：[PreferKey.noAnimScrollPage]，阅读翻页动效门禁；
 *  - 关粒子：[PreferKey.noParticle]，墨爆画布 / 金粒层 / 关系图尘粒 / 地球仪航线粒子订阅 NoParticleRuntimeState 实时态，
 *    B3 设置桥落盘口同步刷新该流（见 B3SettingHost 的 SwitchToggle 分支）；
 *  - 关 3D：[PreferKey.no3D]，地球仪 / 沙盘 / 地图订阅 No3DRuntimeState 实时态，
 *    B3 设置桥落盘口同步刷新该流（见 B3SettingHost 的 SwitchToggle 分支）；
 *  - 黑白灰配色：[PreferKey.enableMangaGray]，灰度配色门禁。
 */
val b3EInkOptions: List<B3EInkOption> = listOf(
    B3EInkOption("关动画", PreferKey.noAnimScrollPage, true),
    B3EInkOption("关粒子", PreferKey.noParticle, true),
    B3EInkOption("关 3D", PreferKey.no3D, true),
    B3EInkOption("黑白灰配色", PreferKey.enableMangaGray, true),
)
