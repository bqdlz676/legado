package io.legado.app.ui.main.my

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import io.legado.app.BuildConfig
import io.legado.app.R
import io.legado.app.constant.AppLog
import io.legado.app.data.appDb
import io.legado.app.ui.about.AboutInkActivity
import io.legado.app.ui.credits.DataCreditsActivity
import io.legado.app.ui.about.ReadRecordActivity
import io.legado.app.ui.book.import.local.ImportBookActivity
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.book.read.stats.ReadStatsActivity
import io.legado.app.ui.annual.AnnualReportActivity
import io.legado.app.ui.book.cache.CacheActivity
import io.legado.app.ui.book.source.manage.BookSourceActivity
import io.legado.app.ui.main.marks.MarksActivity
import io.legado.app.ui.security.SecurityConsoleActivity
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.InkButton
import io.legado.app.ui.components.InkButtonVariant
import io.legado.app.ui.components.InkDivider
import io.legado.app.ui.components.InkDividerVariant
import io.legado.app.ui.components.InkEmptyState
import io.legado.app.ui.components.InkLoadingDots
import io.legado.app.ui.components.motion.InkMotion
import io.legado.app.ui.components.rememberSpringEnter
import io.legado.app.ui.components.springEnter
import io.legado.app.ui.config.b3.B3SettingHost
import io.legado.app.ui.file.FileManageActivity
import io.legado.app.ui.map.astro.SkyActivity
import io.legado.app.ui.map.chronicle.ChronicleHostActivity
import io.legado.app.ui.map.chronicle.ChronicleTarget
import io.legado.app.ui.map.globe.host.GlobeActivity
import io.legado.app.ui.map.inspect.AstroInspectHostActivity
import io.legado.app.ui.map.inspect.AstroInspectTarget
import io.legado.app.ui.map.projroute.ProjRouteHostActivity
import io.legado.app.ui.map.projroute.ProjRouteTarget
import io.legado.app.ui.skin.spec.SpecBookHostActivity
import io.legado.app.utils.NetworkUtils
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 落文 · 我的（主壳第三槽承载壳，X84 挂壳，X97 二期补全）。
 *
 * 〔承载口径〕旧本体 `MyFragment` / `MyInkFragment` 为 Preference / viewBinding 旧壳，
 * 已随 TR2 退役；本壳按「最小 Compose 壳承载」口径：槽位内铺账户区、功能行与星图天象入口行，
 * 动作全部回既有已注册 Activity 与既有 B3 设置面板，不在本壳第二套实现页面编排。
 *
 * 〔X97 补全〕
 *  - 账户区接真实 DAO 统计：阅读本数（阅读记录去重书目数）与总时长（readTime 求和），
 *    IO 线程查询；查询失败回落 null，两项均显「—」，不显假 0；无书时显 0 本 / 0 秒真实空态。
 *  - 功能行：导入本地书 → [ImportBookActivity] 真实导入链；舆图地球仪 → [GlobeActivity]；
 *    退出行先弹二次确认，确认后 finish() 真退出。
 *  - 星图天象八行：星象 [SkyActivity]，对照面板 [AstroInspectHostActivity] 三档，
 *    编年查阅 [ChronicleHostActivity] 两档，投影巡游 [ProjRouteHostActivity] 两档；
 *    Intent 一律由各宿主 launchIntent 构造，不自拼 extra。
 *
 * 〔边界口径〕
 *  - 目标页缺失 / 进程受限：startActivity 抛错收口到 [AppLog] 与可读 toast，不起死键、不崩；
 *  - 统计失败：DAO 查询抛错回落 null，账户区两项显「—」，不把整页打成死态；
 *  - 无书：记录为空时本数 / 时长显真实 0，列表其余入口照常可达，不留空白块。
 *
 * 〔视觉口径（R88 重做）〕
 *  - 纸底 [ComponentTokens.bgPage]；账户卡 / 弹窗绢帛面 [ComponentTokens.bgSurface]，
 *    圆角 [ComponentTokens.cardRadius]；行分隔 [InkDividerVariant.CLOUD_LINE] 发丝线；
 *  - 主字 [ComponentTokens.textPrimary]，次字 [ComponentTokens.textSecondary]，三级字
 *    [ComponentTokens.textTertiary]，暖金饰件 [ComponentTokens.brandGold] / 深金 [ComponentTokens.brandGoldDeep]；
 *  - 条目按压金辉泛色走 [InkMotion.pressFadeTween] 120ms 微过渡，不压尺寸、不挂 Material ripple；
 *  - 进场弹簧复用既有 [rememberSpringEnter] / [springEnter]，不另造动效体系。
 *
 * @param reduceMotion 系统减少动画档，透传给二级设置面板；本壳主体为静态列表。
 */
@Composable
fun MyProfileScreen(
    modifier: Modifier = Modifier,
    reduceMotion: Boolean = false,
) {
    val context = LocalContext.current
    // 设置二级覆盖层在场标记：返回键先收覆盖层，再回我的槽；不新增底部标签、不自建路由。
    var showSettings by remember { mutableStateOf(false) }
    // 退出二次确认在场标记；确认后才 finish，不直接退。
    var showExitConfirm by remember { mutableStateOf(false) }
    // 真实统计快照；null 表示尚未取到或查询失败，账户区回落「—」。
    var stats by remember { mutableStateOf<ProfileStats?>(null) }
    // 统计在途 / 失败落点：在途墨豆，失败落错误态可重试；空态在账户区给导入入口。
    var statsLoading by remember { mutableStateOf(true) }
    var statsFailed by remember { mutableStateOf(false) }
    var retryKey by remember { mutableStateOf(0) }

    LaunchedEffect(retryKey) {
        // 阻塞 Room 查询放 IO 线程；任一步异常 runCatching 收口，回 null 交账户区兜底。
        statsLoading = true
        stats = withContext(Dispatchers.IO) {
            runCatching {
                ProfileStats(
                    bookCount = appDb.readRecordDao.allShow.size,
                    totalTimeMs = appDb.readRecordDao.allTime,
                )
            }.getOrNull()
        }
        statsFailed = stats == null
        statsLoading = false
    }

    // 三组入口表为静态条目：标题 / 副文案只随语言走，组合层取出本地化串后就地组装。
    val recordTitle = stringResource(R.string.read_record)
    val settingTitle = stringResource(R.string.setting)
    val settingOther = stringResource(R.string.other_setting)
    val fileManage = stringResource(R.string.file_manage)
    val exitTitle = stringResource(R.string.exit)
    // B-18：条目标题 / 副文案全部走 strings 资源，不再在组合层写字面量。
    val managedEntries = listOf(
        ProfileEntry(recordTitle, stringResource(R.string.my_entry_record_summary), ProfileTarget.READ_RECORD),
        ProfileEntry(stringResource(R.string.my_entry_stats_title), stringResource(R.string.my_entry_stats_summary), ProfileTarget.READ_STATS),
        ProfileEntry(stringResource(R.string.my_entry_annual_title), stringResource(R.string.my_entry_annual_summary), ProfileTarget.ANNUAL_REPORT),
        ProfileEntry(stringResource(R.string.my_entry_marks_title), stringResource(R.string.my_entry_marks_summary), ProfileTarget.MARKS),
        ProfileEntry(stringResource(R.string.my_entry_security_title), stringResource(R.string.my_entry_security_summary), ProfileTarget.SECURITY),
        ProfileEntry(settingTitle, settingOther, ProfileTarget.SETTINGS),
        ProfileEntry(stringResource(R.string.my_entry_about_title), stringResource(R.string.my_entry_about_summary), ProfileTarget.ABOUT),
        ProfileEntry(stringResource(R.string.my_entry_credits_title), stringResource(R.string.my_entry_credits_summary), ProfileTarget.DATA_CREDITS),
        ProfileEntry(fileManage, stringResource(R.string.my_entry_data_manage_summary), ProfileTarget.DATA_MANAGE),
        ProfileEntry(stringResource(R.string.my_entry_spec_title), stringResource(R.string.my_entry_spec_summary), ProfileTarget.SPEC_BOOK),
    )
    val libraryEntries = listOf(
        ProfileEntry(stringResource(R.string.my_entry_import_title), stringResource(R.string.my_entry_import_summary), ProfileTarget.IMPORT_BOOK),
        ProfileEntry(stringResource(R.string.my_entry_source_title), stringResource(R.string.my_entry_source_summary), ProfileTarget.BOOK_SOURCE),
        ProfileEntry(stringResource(R.string.my_entry_cache_title), stringResource(R.string.my_entry_cache_summary), ProfileTarget.CACHE_BOOK),
        ProfileEntry(stringResource(R.string.my_entry_globe_title), stringResource(R.string.my_entry_globe_summary), ProfileTarget.GLOBE),
        ProfileEntry(exitTitle, stringResource(R.string.my_entry_exit_summary), ProfileTarget.EXIT),
    )
    // B-10：星图天象用户条目与开发对照面板拆开；对照面板仅 DEBUG 包可见，正式包经军图聚合半屏可达。
    val skyEntries = listOf(
        ProfileEntry(stringResource(R.string.my_entry_sky_title), stringResource(R.string.my_entry_sky_summary), ProfileTarget.SKY),
    )
    val devEntries = if (BuildConfig.DEBUG) listOf(
        ProfileEntry(stringResource(R.string.my_entry_inspect_mark_title), stringResource(R.string.my_entry_inspect_mark_summary), ProfileTarget.INSPECT_MARK),
        ProfileEntry(stringResource(R.string.my_entry_inspect_loss_title), stringResource(R.string.my_entry_inspect_loss_summary), ProfileTarget.INSPECT_LOSS),
        ProfileEntry(stringResource(R.string.my_entry_inspect_rank_title), stringResource(R.string.my_entry_inspect_rank_summary), ProfileTarget.INSPECT_RANK),
        ProfileEntry(stringResource(R.string.my_entry_chronicle_event_title), stringResource(R.string.my_entry_chronicle_event_summary), ProfileTarget.CHRONICLE_EVENT),
        ProfileEntry(stringResource(R.string.my_entry_chronicle_omen_title), stringResource(R.string.my_entry_chronicle_omen_summary), ProfileTarget.CHRONICLE_OMEN),
        ProfileEntry(stringResource(R.string.my_entry_proj_convert_title), stringResource(R.string.my_entry_proj_convert_summary), ProfileTarget.PROJ_CONVERT),
        ProfileEntry(stringResource(R.string.my_entry_proj_route_title), stringResource(R.string.my_entry_proj_route_summary), ProfileTarget.PROJ_ROUTE),
    ) else emptyList()

    // 壳内态（设置覆盖层 / 退出确认）在组合层截获；Activity 跳转交分派收口。
    // 目标分派：壳内态（设置覆盖层 / 退出确认）就地截获，其余交 Activity 分派收口。
    // 为什么拆成 target 级入口：页头「导入本地书」手上只有目标枚举、拿不到 ProfileEntry
    // （条目表里没有这一行），但跳转口径必须与列表行完全一致，所以两者共用同一个分派函数。
    fun dispatchTarget(target: ProfileTarget) {
        when (target) {
            ProfileTarget.SETTINGS -> showSettings = true
            ProfileTarget.EXIT -> showExitConfirm = true
            else -> context.dispatchProfileTarget(target)
        }
    }

    fun handleEntry(entry: ProfileEntry) = dispatchTarget(entry.target)

    // 页面入场 spring：复用仓内既有 rememberSpringEnter 先例（R79 发现页 / 搜索页同口径）。
    val enter = rememberSpringEnter(visible = true)

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ComponentTokens.bgPage)
            .springEnter(enter),
    ) {
        Column(Modifier.fillMaxSize()) {
            MyAccountHeader(
                modifier = Modifier.fillMaxWidth(),
                stats = stats,
                loading = statsLoading,
                failed = statsFailed,
                onRetry = { retryKey++ },
                onImportBook = { dispatchTarget(ProfileTarget.IMPORT_BOOK) },
            )
            LazyColumn(
                Modifier.weight(1f),
                contentPadding = PaddingValues(
                    horizontal = ComponentTokens.spaceMd,
                    vertical = ComponentTokens.spaceMd,
                ),
                verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceMd),
            ) {
                item { ProfileGroupHeader(stringResource(R.string.my_group_record)) }
                itemsIndexed(managedEntries, key = { _, entry -> entry.target.name }) { index, entry ->
                    ProfileRowCard(entry, index == managedEntries.lastIndex) {
                        handleEntry(entry)
                    }
                }

                item { ProfileGroupHeader(stringResource(R.string.my_group_library)) }
                itemsIndexed(libraryEntries, key = { _, entry -> entry.target.name }) { index, entry ->
                    ProfileRowCard(entry, index == libraryEntries.lastIndex) {
                        handleEntry(entry)
                    }
                }

                item { ProfileGroupHeader(stringResource(R.string.my_group_sky)) }
                itemsIndexed(skyEntries, key = { _, entry -> entry.target.name }) { index, entry ->
                    ProfileRowCard(entry, index == skyEntries.lastIndex) {
                        handleEntry(entry)
                    }
                }

                if (devEntries.isNotEmpty()) {
                    item { ProfileGroupHeader(stringResource(R.string.my_group_dev)) }
                    itemsIndexed(devEntries, key = { _, entry -> entry.target.name }) { index, entry ->
                        ProfileRowCard(entry, index == devEntries.lastIndex) {
                            handleEntry(entry)
                        }
                    }
                }
            }
        }

        // 设置二级覆盖层：复用既有 B3 面板；在场时返回键先收面板，不把我的槽压进返回栈。
        if (showSettings) {
            BackHandler { showSettings = false }
            B3SettingHost(modifier = Modifier.fillMaxSize(), reduceMotion = reduceMotion)
        }

        // 退出二次确认：取消回列表；确认才 finish() 真退出。
        if (showExitConfirm) {
            ExitConfirmDialog(
                onConfirm = {
                    showExitConfirm = false
                    runCatching { (context as? Activity)?.finish() }
                        .onFailure { AppLog.put("我的页退出失败", it) }
                },
                onDismiss = { showExitConfirm = false },
            )
        }
    }
}

/** 我的页入口目标枚举；稳定键供列表项复用定位，不携带视图态。 */
private enum class ProfileTarget {
    READ_RECORD,
    READ_STATS,
    ANNUAL_REPORT,
    MARKS,
    SETTINGS,
    ABOUT,
    DATA_CREDITS,
    DATA_MANAGE,
    IMPORT_BOOK,
    BOOK_SOURCE,
    CACHE_BOOK,
    GLOBE,
    EXIT,
    SKY,
    INSPECT_MARK,
    INSPECT_LOSS,
    INSPECT_RANK,
    CHRONICLE_EVENT,
    CHRONICLE_OMEN,
    PROJ_CONVERT,
    PROJ_ROUTE,
    SPEC_BOOK,
    SECURITY,
}

/** 入口行模型：标题 / 副文案 / 目标枚举；行视觉收口到 [ProfileRowCard]。 */
private data class ProfileEntry(
    val title: String,
    val summary: String,
    val target: ProfileTarget,
)

@Composable
private fun ProfileGroupHeader(title: String) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(
                start = ComponentTokens.spaceSm,
                end = ComponentTokens.spaceSm,
                top = ComponentTokens.spaceMd,
                bottom = ComponentTokens.spaceXs,
            ),
    ) {
        BasicText(
            text = title,
            style = TextStyle(
                color = ComponentTokens.textSecondary,
                fontSize = 12.sp,
                fontFamily = InkFonts.composeFamily,
                fontWeight = FontWeight.Medium,
            ),
        )
    }
}

/**
 * 行装配：标题 / 副文案 / 箭头与分隔线收口到 [ProfileRowCard]。
 * 按压金辉泛色走既有 120ms 微过渡回落，不压尺寸、不挂 Material ripple。
 */
@Composable
private fun ProfileRowCard(entry: ProfileEntry, showDivider: Boolean, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val overlayAlpha by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = InkMotion.pressFadeTween(),
        label = "profile-row-press",
    )

    Box(
        Modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            )
            // B-11：读屏名称合并标题 / 副文案，角色按钮；箭头不单独念副本。
            .semantics {
                contentDescription = if (entry.summary.isBlank()) entry.title else "${entry.title} · ${entry.summary}"
                role = Role.Button
            }
            .padding(horizontal = ComponentTokens.spaceMd, vertical = ComponentTokens.spaceSm),
    ) {
        if (overlayAlpha > 0f) {
            Box(
                Modifier.matchParentSize()
                    .background(ComponentTokens.brandGold.copy(alpha = 0.10f * overlayAlpha)),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                BasicText(
                    text = entry.title,
                    style = TextStyle(
                        color = ComponentTokens.textPrimary,
                        fontSize = 15.sp,
                        fontFamily = InkFonts.composeFamily,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (entry.summary.isNotBlank()) {
                    Spacer(Modifier.height(ComponentTokens.spaceXs))
                    BasicText(
                        text = entry.summary,
                        style = TextStyle(
                            color = ComponentTokens.textSecondary,
                            fontSize = 12.sp,
                            fontFamily = InkFonts.composeSansFamily,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(ComponentTokens.spaceSm))
            ProfileChevron()
        }
    }

    if (showDivider) {
        Box(Modifier.padding(start = ComponentTokens.spaceMd)) {
            InkDivider(InkDividerVariant.CLOUD_LINE)
        }
    }
}

/** 右向 chevron：Canvas 两段折线构成「>」，三级字色描边；不引 material-icons 依赖。 */
@Composable
private fun ProfileChevron() {
    Canvas(modifier = Modifier.size(24.dp)) {
        val stroke = 2.dp.toPx()
        val path = Path().apply {
            moveTo(size.width * 0.30f, size.height * 0.28f)
            lineTo(size.width * 0.62f, size.height * 0.50f)
            lineTo(size.width * 0.30f, size.height * 0.72f)
        }
        drawPath(
            path = path,
            color = ComponentTokens.textTertiary,
            style = Stroke(width = stroke, cap = StrokeCap.Round),
        )
    }
}

/**
 * 点击分派：设置 / 退出为壳内态，调用方先截走；其余全部拉起既有 Activity。
 * 面板类 Intent 仅由各宿主 launchIntent 构造，本壳不自拼 extra。
 */
private fun Context.dispatchProfileTarget(target: ProfileTarget) {
    when (target) {
        ProfileTarget.READ_RECORD ->
            launchProfileIntent(Intent(this, ReadRecordActivity::class.java), "阅读记录")

        ProfileTarget.READ_STATS ->
            launchProfileIntent(Intent(this, ReadStatsActivity::class.java), "阅读统计")

        ProfileTarget.ANNUAL_REPORT ->
            launchProfileIntent(Intent(this, AnnualReportActivity::class.java), "年度书单")

        ProfileTarget.MARKS ->
            launchProfileIntent(Intent(this, MarksActivity::class.java), "书摘书签与划线")

        ProfileTarget.ABOUT ->
            launchProfileIntent(Intent(this, AboutInkActivity::class.java), "关于落文")

        ProfileTarget.DATA_CREDITS ->
            launchProfileIntent(Intent(this, DataCreditsActivity::class.java), "数据来源出处汇总")

        ProfileTarget.DATA_MANAGE ->
            launchProfileIntent(Intent(this, FileManageActivity::class.java), "文件管理")

        ProfileTarget.IMPORT_BOOK ->
            launchProfileIntent(Intent(this, ImportBookActivity::class.java), "导入本地书")

        ProfileTarget.BOOK_SOURCE ->
            launchProfileIntent(Intent(this, BookSourceActivity::class.java), "书源管理")
        ProfileTarget.CACHE_BOOK ->
            launchProfileIntent(Intent(this, CacheActivity::class.java), "缓存管理")

        ProfileTarget.GLOBE ->
            launchProfileIntent(Intent(this, GlobeActivity::class.java), "舆图地球仪")

        ProfileTarget.SKY ->
            launchProfileIntent(Intent(this, SkyActivity::class.java), "星象天象")

        ProfileTarget.INSPECT_MARK ->
            launchProfileIntent(AstroInspectHostActivity.launchIntent(this, AstroInspectTarget.MARK), "星等外观对照")

        ProfileTarget.INSPECT_LOSS ->
            launchProfileIntent(AstroInspectHostActivity.launchIntent(this, AstroInspectTarget.LOSS), "战损推演")

        ProfileTarget.INSPECT_RANK ->
            launchProfileIntent(AstroInspectHostActivity.launchIntent(this, AstroInspectTarget.RANK), "战功榜")

        ProfileTarget.CHRONICLE_EVENT ->
            launchProfileIntent(ChronicleHostActivity.launchIntent(this, ChronicleTarget.CHRONICLE), "编年事件查阅")

        ProfileTarget.CHRONICLE_OMEN ->
            launchProfileIntent(ChronicleHostActivity.launchIntent(this, ChronicleTarget.OMEN), "谶兆异象查阅")

        ProfileTarget.PROJ_CONVERT ->
            launchProfileIntent(ProjRouteHostActivity.launchIntent(this, ProjRouteTarget.PROJ), "投影换算")

        ProfileTarget.PROJ_ROUTE ->
            launchProfileIntent(ProjRouteHostActivity.launchIntent(this, ProjRouteTarget.ROUTE), "巡游路径")

        ProfileTarget.SPEC_BOOK ->
            launchProfileIntent(SpecBookHostActivity.launchIntent(this), "装帧规格")

        ProfileTarget.SECURITY ->
            launchProfileIntent(Intent(this, SecurityConsoleActivity::class.java), "安全台")

        // 壳内态：SETTINGS / EXIT 由调用方在组合层截获，不走本分派。
        ProfileTarget.SETTINGS, ProfileTarget.EXIT -> Unit
    }
}

/**
 * 账户区：本应用无账号体系，固定访客档；联网状态只影响副文案，不隐藏入口。
 * 取不到联网判定时回落视为在线（[runCatching] 兜底），避免权限 / 机型差异把整页打成离线死态。
 * 统计块：在途显墨豆；失败显错误态 + 重试；有值后按真实本数 / 时长呈现，无书显 0。
 */
@Composable
private fun MyAccountHeader(
    modifier: Modifier,
    stats: ProfileStats?,
    loading: Boolean,
    failed: Boolean,
    onRetry: () -> Unit,
    onImportBook: () -> Unit,
) {
    val online = remember { runCatching { NetworkUtils.isAvailable() }.getOrDefault(true) }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = ComponentTokens.spaceMd, vertical = ComponentTokens.spaceMd)
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .background(ComponentTokens.bgSurface)
            .padding(ComponentTokens.spaceMd),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(ComponentTokens.brandGold.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = stringResource(R.string.my_guest_avatar),
                    style = TextStyle(
                        color = ComponentTokens.brandGoldDeep,
                        fontFamily = InkFonts.composeTitleFamily,
                        fontSize = 18.sp,
                    ),
                )
            }
            Spacer(Modifier.width(ComponentTokens.spaceSm))
            Column {
                BasicText(
                    text = stringResource(R.string.my_guest_name),
                    style = TextStyle(
                        color = ComponentTokens.textPrimary,
                        fontFamily = InkFonts.composeTitleFamily,
                        fontSize = 17.sp,
                    ),
                )
                Spacer(Modifier.height(ComponentTokens.spaceXs))
                BasicText(
                    text = if (online) {
                        stringResource(R.string.my_guest_online)
                    } else {
                        stringResource(R.string.my_guest_offline)
                    },
                    style = TextStyle(
                        color = ComponentTokens.textSecondary,
                        fontFamily = InkFonts.composeSansFamily,
                        fontSize = 12.sp,
                    ),
                )
            }
        }

        Spacer(Modifier.height(ComponentTokens.spaceMd))

        when {
            loading -> Row(verticalAlignment = Alignment.CenterVertically) {
                InkLoadingDots()
                Spacer(Modifier.width(ComponentTokens.spaceSm))
                BasicText(
                    text = stringResource(R.string.my_stats_loading),
                    style = TextStyle(
                        color = ComponentTokens.textTertiary,
                        fontFamily = InkFonts.composeSansFamily,
                        fontSize = 12.sp,
                    ),
                )
            }

            failed -> InkEmptyState(
                message = stringResource(R.string.my_stats_failed),
                offline = true,
                compact = true,
                actionLabel = stringResource(R.string.retry),
                onAction = onRetry,
            )

            else -> {
                Row(horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceMd)) {
                    StatBlock(
                        label = stringResource(R.string.my_stat_book_count),
                        value = stats?.bookCount?.let { "$it 本" } ?: "—",
                    )
                    StatBlock(
                        label = stringResource(R.string.my_stat_total_time),
                        value = stats?.totalTimeMs?.let { formatProfileDuration(it) } ?: "—",
                    )
                }
                if (stats?.bookCount == 0) {
                    InkEmptyState(
                        message = stringResource(R.string.my_stat_empty),
                        compact = true,
                        actionLabel = stringResource(R.string.my_entry_import_title),
                        onAction = onImportBook,
                    )
                }
            }
        }
    }
}

/** 单个统计块：小标题三级字，数值主字宋体；失败态由调用方传入「—」。 */
@Composable
private fun StatBlock(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs)) {
        BasicText(
            text = label,
            style = TextStyle(
                color = ComponentTokens.textTertiary,
                fontFamily = InkFonts.composeSansFamily,
                fontSize = 11.sp,
            ),
        )
        BasicText(
            text = value,
            style = TextStyle(
                color = ComponentTokens.textPrimary,
                fontFamily = InkFonts.composeTitleFamily,
                fontSize = 15.sp,
            ),
        )
    }
}

/**
 * 拉起既有内部 Activity：启动失败收口到 [AppLog] 与可读 toast，不留点了没反应的死键。
 * 与发现页宿主同一兜底口径（runCatching + 日志 + toast），不在本壳另造异常分支。
 */
private fun Context.launchProfileIntent(intent: Intent, label: String) {
    runCatching { startActivity(intent) }
        .onFailure {
            AppLog.put("我的页打开 $label 失败", it)
            toastOnUi(getString(R.string.my_entry_open_failed))
        }
}

/** 退出二次确认弹窗：取消回列表；确认回调交宿主 finish。不引 Material AlertDialog，色值走冻结令牌。 */
@Composable
private fun ExitConfirmDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(ComponentTokens.cardRadius))
                .background(ComponentTokens.bgSurface)
                .padding(ComponentTokens.spaceMd),
            verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm),
        ) {
            BasicText(
                text = stringResource(R.string.my_exit_dialog_title),
                style = TextStyle(
                    color = ComponentTokens.textPrimary,
                    fontFamily = InkFonts.composeTitleFamily,
                    fontSize = 16.sp,
                ),
            )
            BasicText(
                text = stringResource(R.string.my_exit_dialog_message),
                style = TextStyle(
                    color = ComponentTokens.textSecondary,
                    fontFamily = InkFonts.composeSansFamily,
                    fontSize = 13.sp,
                ),
            )
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                InkButton(
                    stringResource(R.string.cancel),
                    onDismiss,
                    variant = InkButtonVariant.GHOST,
                )
                Spacer(Modifier.width(ComponentTokens.spaceSm))
                InkButton(
                    stringResource(R.string.ok),
                    onConfirm,
                    variant = InkButtonVariant.PRIMARY,
                )
            }
        }
    }
}

/** 统计快照：本数取阅读记录去重书目数，时长取 readTime 求和（毫秒）。 */
private data class ProfileStats(
    val bookCount: Int,
    val totalTimeMs: Long,
)

/** 时长收口：零长显 0 秒；不足一小时显分钟，超过小时合并时 / 分，不堆砌空档。 */
private fun formatProfileDuration(ms: Long): String {
    if (ms <= 0) return "0秒"
    val totalMinutes = ms / (1000 * 60)
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return when {
        hours > 0 -> "${hours}小时" + if (minutes > 0) "${minutes}分钟" else ""
        minutes > 0 -> "${minutes}分钟"
        else -> "0秒"
    }
}
