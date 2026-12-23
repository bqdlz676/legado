package io.legado.app.ui.book.read

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.R
import io.legado.app.help.config.AppConfig
import io.legado.app.help.source.getSourceType
import io.legado.app.lib.dialogs.alert
import io.legado.app.model.ReadManga
import io.legado.app.ui.browser.WebViewActivity
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.SpringEnterState
import io.legado.app.ui.components.springEnter
import io.legado.app.ui.components.frostGlass
import io.legado.app.ui.components.contract.ComponentSystemParams
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.book.read.ink.InkIconButton
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.utils.openUrl
import io.legado.app.utils.startActivity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 漫画阅读底栏 / 顶栏菜单（落文 Compose 壳承接件）。
 *
 * 旧 `view_manga_menu.xml` 与 `ViewMangaMenuBinding` 已随旧壳删除；本件把标题栏、章节入口、
 * 上一章 / 下一章、页内滑杆、追更状态胶囊逐条搬到 Compose。对外契约逐字保留：
 * [CallBack] 三回调、`runMenuIn / runMenuOut / upSeekBar / setRightToLeft / canShowMenu` 公开方法名不变。
 *
 * 视觉：顶栏 / 底栏同走一条 spring 出入（不允许一滑一淡），面板为磨砂毛玻璃 + 皮肤发丝描边；
 * 追更状态压成极轻的毛玻璃胶囊，预取进度用暖金细线，不用系统进度条。
 * 取色只走 [LocalSkin.current.palette] 与 [ComponentTokens]，屏内不内联 hex、不造裸色值。
 */
class MangaMenu(val callback: CallBack) {

    /** 菜单是否在场（Compose 状态，驱动遮罩 / 顶底栏出入）。 */
    var visible by mutableStateOf(false)

    /** 旧壳同名标记：菜单收起步态，硬件键 MENU 复用。 */
    var canShowMenu: Boolean = false

    var chapterName by mutableStateOf("")
    var chapterUrl by mutableStateOf("")
    var sourceName by mutableStateOf("")

    /** 书名标题：旧壳 setTitle(book.name) 在 Compose 顶栏的落点。 */
    var bookName by mutableStateOf("")
    var seekProgress by mutableStateOf(0)
    var seekMax by mutableStateOf(0)
    var rtl by mutableStateOf(false)

    fun runMenuIn() {
        visible = true
        canShowMenu = true
        callback.upSystemUiVisibility(true)
    }

    fun runMenuOut() {
        visible = false
        canShowMenu = false
        callback.upSystemUiVisibility(false)
    }

    fun upSeekBar(value: Int, count: Int) {
        seekMax = (count - 1).coerceAtLeast(0)
        seekProgress = value.coerceIn(0, seekMax)
    }

    fun setRightToLeft(enabled: Boolean) {
        rtl = enabled
    }

    interface CallBack {
        fun openBookInfoActivity()
        fun upSystemUiVisibility(menuIsVisible: Boolean)
        fun skipToPage(index: Int)
    }
}

/**
 * 追更 / 预取屏侧状态聚合（字段来源见回执「自动拉取屏侧接线」）。
 *
 * 状态只读既有来源：AutoTask 规则开关 / 上次拉取时间、CacheBook 缓存进度、网络可达性；
 * 屏内不另造一套持久化状态。新章节数无既有持久字段，由 DB 章节列表相对当前章节本地聚合。
 */
class FollowUpState {
    /** 追更开关（AutoTask 规则 enable）。 */
    var enabled by mutableStateOf(false)

    /** 上次拉取时间戳（AutoTaskRule.lastRunAt），0 表示从未拉取。 */
    var lastRunAt by mutableStateOf(0L)

    /** 本次新章节数（本地聚合：DB 列表中位于当前章节之后的未读章数）。 */
    var newCount by mutableStateOf(0)

    /** 预取是否在进行（CacheBookModel.isRun）。 */
    var running by mutableStateOf(false)

    /** 排队等待章数（ChapterDownloadState.waitCount）。 */
    var waiting by mutableStateOf(0)

    /** 下载中章数（ChapterDownloadState.runningCount）。 */
    var runningCount by mutableStateOf(0)

    /** 本批已成功章数（CacheBook.successDownloadSet 按 bookUrl 前缀过滤后的条数）。 */
    var successCount by mutableStateOf(0)

    /** 本批失败章数（CacheBook.errorDownloadMap 按 bookUrl 前缀过滤后的条数）。 */
    var errorCount by mutableStateOf(0)

    /** 网络是否不可达。 */
    var offline by mutableStateOf(false)

    /** 规则记录的最近一次错误文案（AutoTaskRule.lastError）。 */
    var errorMessage by mutableStateOf("")

    /** 预取总量（排队 + 下载中 + 已成功）。 */
    val total: Int get() = waiting + runningCount + successCount
}

/**
 * 漫画菜单浮层：遮罩 + 顶栏 + 底栏 + 追更胶囊。
 *
 * @param menu 菜单桥状态。
 * @param follow 追更聚合状态。
 * @param onToggleFollow 追更开关切换回调（宿主落 AutoTask 规则）。
 * @param onRetry 预取失败重试回调（宿主重新入队缓存并刷新当前章）。
 */
@Composable
fun MangaMenuOverlay(
    menu: MangaMenu,
    follow: FollowUpState,
    enter: SpringEnterState,
    onToggleFollow: (Boolean) -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    onOpenMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    // 当前皮肤色板：缺省回落绢帛墨金，未提供 skin 时不抛异常；浮层取色统一从这里出。
    val palette = LocalSkin.current.palette
    Box(modifier.fillMaxSize()) {
        // 茶玻遮罩：点按收起菜单（旧 vwMenuBg 行为）；透明度随同一 spring 进退。
        // 适用条件：遮罩压暗整屏，色值取皮肤 scrim（自带 alpha），再按入场进度插值淡入。
        Box(
            Modifier
                .matchParentSize()
                .background(Color(palette.scrim).copy(alpha = enter.alpha))
                .pointerInput(menu.visible) {
                    detectTapGestures { menu.runMenuOut() }
                },
        )

        // 顶栏：书源 / 章节入口。磨砂毛玻璃 + 发丝描边，让出状态栏；书源行 48dp 触控热区。
        Column(
            Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .springEnter(enter)
                .statusBarsPadding()
                .frostGlass(
                    shape = RoundedCornerShape(
                        bottomStart = ComponentTokens.sheetRadius,
                        bottomEnd = ComponentTokens.sheetRadius,
                    ),
                )
                .border(
                    1.dp,
                    // 描边取皮肤发丝线槽：浮层 1dp 金边统一口径，不在屏内另配金色透明度。
                    Color(palette.strokeHairline),
                    RoundedCornerShape(
                        bottomStart = ComponentTokens.sheetRadius,
                        bottomEnd = ComponentTokens.sheetRadius,
                    ),
                ),
        ) {
            // 面板握把：发丝细线，对齐组件库 grabber 尺寸口径。
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(top = ComponentTokens.spaceSm),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(
                            width = ComponentTokens.sheetGrabberWidth,
                            height = ComponentTokens.sheetGrabberHeight,
                        )
                        .clip(RoundedCornerShape(ComponentTokens.pillRadius))
                        .background(Color(palette.strokeHairline)),
                )
            }
            // 导航行：返回 / 书名标题 / 更多（旧 TitleBar 自带返回箭头与系统溢出菜单的 Compose 落点）。
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp)
                    .padding(horizontal = ComponentTokens.spaceMd, vertical = ComponentTokens.spaceXs),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm),
            ) {
                InkIconAction(
                    iconRes = R.drawable.ic_arrow_back,
                    description = context.getString(R.string.back),
                    onClick = onBack,
                    tint = Color(palette.textSecondary),
                )
                androidx.compose.foundation.text.BasicText(
                    text = menu.bookName,
                    modifier = Modifier.weight(1f),
                    style = TextStyle(
                        color = Color(palette.textPrimary),
                        fontSize = 16.sp,
                        fontFamily = InkFonts.composeFamily,
                    ),
                    maxLines = 1,
                )
                InkIconAction(
                    iconRes = R.drawable.ic_more_vert,
                    description = context.getString(R.string.menu),
                    onClick = onOpenMore,
                    tint = Color(palette.textSecondary),
                )
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable { menu.callback.openBookInfoActivity() }
                    .heightIn(min = 48.dp)
                    .padding(horizontal = ComponentTokens.spaceMd, vertical = ComponentTokens.spaceSm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm),
            ) {
                Box(
                    Modifier
                        .size(6.dp)
                        .clip(RoundedCornerShape(ComponentTokens.pillRadius))
                        .background(ComponentTokens.brandGold),
                )
                androidx.compose.foundation.text.BasicText(
                    text = menu.sourceName.ifBlank { context.getString(R.string.book_source) },
                    style = TextStyle(
                        // 书源行属次级正文：取皮肤二级文字槽，与主标题拉开层次。
                        color = Color(palette.textSecondary),
                        fontSize = 15.sp,
                        fontFamily = InkFonts.composeFamily,
                    ),
                )
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = ComponentTokens.spaceMd,
                        vertical = ComponentTokens.spaceXs,
                    ),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm),
            ) {
                if (menu.chapterName.isNotBlank()) {
                    ChapterChip(menu.chapterName, menu)
                }
                if (menu.chapterUrl.isNotBlank()) {
                    ChapterChip(menu.chapterUrl, menu)
                }
            }
        }

        // 底栏：上一章 / 页内滑杆 / 下一章 + 追更胶囊。
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .springEnter(enter)
                .navigationBarsPadding(),
        ) {
            FollowUpCapsule(
                follow,
                onToggleFollow,
                onRetry,
                Modifier.padding(horizontal = ComponentTokens.spaceMd, vertical = ComponentTokens.spaceXs),
            )
            Row(
                Modifier
                    .fillMaxWidth()
                    .frostGlass(
                        shape = RoundedCornerShape(
                            topStart = ComponentTokens.sheetRadius,
                            topEnd = ComponentTokens.sheetRadius,
                        ),
                    )
                    .border(
                        1.dp,
                        // 底栏描边同顶栏：发丝线槽，保证浮层描边口径一致。
                        Color(palette.strokeHairline),
                        RoundedCornerShape(
                            topStart = ComponentTokens.sheetRadius,
                            topEnd = ComponentTokens.sheetRadius,
                        ),
                    )
                    .padding(horizontal = ComponentTokens.spaceMd, vertical = ComponentTokens.spaceSm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                BarAction(
                    text = context.getString(R.string.previous_chapter),
                    onClick = { ReadManga.moveToPrevChapter(true) },
                )
                MenuSeekBar(menu, Modifier.weight(1f))
                BarAction(
                    text = context.getString(R.string.next_chapter),
                    onClick = { ReadManga.moveToNextChapter(true) },
                )
                // 设置入口：底栏溢出动作收口到同一「更多」半屏（旧系统溢出菜单 Compose 落点）。
                InkIconAction(
                    iconRes = R.drawable.ic_settings,
                    description = context.getString(R.string.setting),
                    onClick = onOpenMore,
                    tint = Color(palette.textSecondary),
                )
            }
        }
    }
}

/**
 * 墨触图标动作：复用组件库 [InkIconButton] 按压朱砂覆盖层与木鱼音，48dp 最小触控热区；
 * 图标描边取皮肤二级文字槽，不在屏内自绘 ripple。
 */
@Composable
private fun InkIconAction(
    iconRes: Int,
    description: String,
    onClick: () -> Unit,
    tint: Color,
) {
    InkIconButton(
        onClick = onClick,
        modifier = Modifier.size(ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp),
    ) {
        Image(
            painter = painterResource(iconRes),
            contentDescription = description,
            modifier = Modifier.size(24.dp),
            colorFilter = ColorFilter.tint(tint),
        )
    }
}

/**
 * 章节入口chip：绢帛磨砂底 + 发丝描边，44dp 触控热区；点按进章节、长按弹浏览器选择，
 * 回调口径与旧 ChapterLabel 逐字一致。
 */
@Composable
private fun ChapterChip(text: String, menu: MangaMenu) {
    val context = LocalContext.current
    val palette = LocalSkin.current.palette
    Box(
        Modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(ComponentTokens.chipRadius))
            // chip 半透底取皮肤浮起面：磨砂层之外的保底 tint，不直接铺实纸色。
            .background(Color(palette.paperRaised))
            .border(
                1.dp,
                Color(palette.strokeHairline),
                RoundedCornerShape(ComponentTokens.chipRadius),
            )
            .combinedClickable(
                onClick = { openChapter(context, menu) },
                onLongClick = {
                    context.alert(R.string.open_fun) {
                        setMessage(R.string.use_browser_open)
                        okButton { AppConfig.readUrlInBrowser = true }
                        noButton { AppConfig.readUrlInBrowser = false }
                    }
                },
            )
            .padding(horizontal = ComponentTokens.spaceSm, vertical = ComponentTokens.spaceXs),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.text.BasicText(
            text = text,
            style = TextStyle(
                // 章节名属三级辅助字：取皮肤三级文字槽，弱化在书源行之后。
                color = Color(palette.textTertiary),
                fontSize = 13.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
    }
}

/** 章节翻页动作：48dp 触控热区 + 墨触圆角底，回调口径与旧 BarAction 一致。 */
@Composable
private fun BarAction(text: String, onClick: () -> Unit) {
    val palette = LocalSkin.current.palette
    Box(
        Modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
            .clickable(onClick = onClick)
            .padding(horizontal = ComponentTokens.spaceMd, vertical = ComponentTokens.spaceSm),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.foundation.text.BasicText(
            text = text,
            style = TextStyle(
                // 翻页动作标签属次级正文：二级文字槽，与滑杆三级占位区分。
                color = Color(palette.textSecondary),
                fontSize = 14.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
    }
}

/**
 * 页内滑杆：自绘轨道 + 暖金拇指，点按定位 / 横向拖拽回传页码（旧 ThemeSeekBar 行为）。
 * 拖拽 / 点按都经 [MangaMenu.CallBack.skipToPage] 回传，不在滑杆内直接改阅读位置。
 */
@Composable
private fun MenuSeekBar(menu: MangaMenu, modifier: Modifier = Modifier) {
    var trackWidth by remember { mutableIntStateOf(0) }
    val palette = LocalSkin.current.palette
    val fraction = if (menu.seekMax <= 0) 0f else menu.seekProgress.toFloat() / menu.seekMax.toFloat()

    fun progressAt(x: Float): Int {
        if (trackWidth <= 0 || menu.seekMax <= 0) return menu.seekProgress
        return (x / trackWidth.toFloat() * menu.seekMax).toInt().coerceIn(0, menu.seekMax)
    }

    Box(
        modifier
            .heightIn(min = 48.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(ComponentTokens.pillRadius))
            .pointerInput(menu.seekMax) {
                detectTapGestures { offset -> menu.callback.skipToPage(progressAt(offset.x)) }
            }
            .pointerInput(menu.seekMax) {
                detectHorizontalDragGestures { change, _ -> menu.callback.skipToPage(progressAt(change.position.x)) }
            }
            .padding(horizontal = ComponentTokens.spaceSm),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                // 未走轨道取发丝线槽：墨 8% 细分隔线的统一新口径。
                .background(Color(palette.strokeHairline)),
        )
        Box(
            Modifier
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(ComponentTokens.brandCopper),
        )
        val thumbStartDp = with(LocalDensity.current) {
            (fraction * trackWidth).toInt().coerceAtLeast(0).toDp()
        }
        Box(
            Modifier
                .padding(start = thumbStartDp)
                .size(18.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(ComponentTokens.brandGold)
                .border(1.dp, Color(palette.strokeHairline), RoundedCornerShape(9.dp)),
        )
    }
}

/**
 * 追更状态胶囊：毛玻璃轻底 + 暖金细线进度。
 *
 * 状态优先级：离线暂停 > 拉取失败重试 > 追更中 > 空闲已开启 > 关闭（隐藏）。
 * 拉取进行中不阻塞翻页 / 缩放，胶囊只反映后台预取状态。
 */
@Composable
private fun FollowUpCapsule(
    follow: FollowUpState,
    onToggleFollow: (Boolean) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (!follow.enabled && !follow.running && follow.errorCount == 0 && !follow.offline) {
        return
    }

    val palette = LocalSkin.current.palette
    val statusText = when {
        follow.offline -> "已暂停 · 等待网络"
        follow.errorCount > 0 || follow.errorMessage.isNotBlank() -> "拉取失败 · 重试"
        follow.running -> "追更中 ${follow.successCount}/${follow.total}"
        follow.lastRunAt > 0 -> {
            val time = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(follow.lastRunAt))
            "上次拉取 $time · 新章 ${follow.newCount}"
        }
        else -> "追更中"
    }
    val statusColor = when {
        // 离线 / 空闲：三级辅助字。
        follow.offline -> Color(palette.textTertiary)
        // 失败重试：朱砂强调槽，只在错误态点亮。
        follow.errorCount > 0 || follow.errorMessage.isNotBlank() -> Color(palette.accent)
        // 追更中：二级正文。
        follow.running -> Color(palette.textSecondary)
        else -> Color(palette.textTertiary)
    }
    val progressFraction = if (follow.total <= 0) 0f else follow.successCount.toFloat() / follow.total.toFloat()

    Row(
        modifier
            .heightIn(min = 44.dp)
            .frostGlass(shape = RoundedCornerShape(ComponentTokens.chipRadius))
            .border(1.dp, Color(palette.strokeHairline), RoundedCornerShape(ComponentTokens.chipRadius))
            .padding(horizontal = ComponentTokens.spaceMd, vertical = ComponentTokens.spaceXs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm),
    ) {
        FollowSwitch(checked = follow.enabled, onCheckedChange = onToggleFollow)
        androidx.compose.foundation.text.BasicText(
            text = statusText,
            modifier = Modifier
                .weight(1f)
                .clip(RoundedCornerShape(ComponentTokens.chipRadius))
                .clickable(enabled = follow.errorCount > 0 || follow.errorMessage.isNotBlank()) { onRetry() },
            style = TextStyle(
                color = statusColor,
                fontSize = 12.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
        if (follow.running) {
            Box(
                Modifier
                    .weight(1f)
                    .height(1.dp)
                    .clip(RoundedCornerShape(1.dp))
                    // 进度轨道底：暖金二阶金压 25% 透明度，保持旧细线低存在感。
                    .background(Color(palette.gold2).copy(alpha = 0.25f)),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(progressFraction.coerceIn(0f, 1f))
                        .height(1.dp)
                        .background(ComponentTokens.brandGold),
                )
            }
        }
    }
}

/** 追更开关：小金轨 + 暖金拇指，跟随开关状态滑动。 */
@Composable
private fun FollowSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val palette = LocalSkin.current.palette
    // 快照：semantics 接收者上同名 `selected` 扩展读即抛，不能直接 `selected = checked`。
    val checkedSnapshot = checked
    val label = stringResource(R.string.follow_switch_label)
    val stateDesc = stringResource(
        if (checkedSnapshot) R.string.switch_state_on else R.string.switch_state_off,
    )
    Box(
        Modifier
            // 命中区与视觉分离：外层最小 48dp×48dp 触控目标，内层胶囊保留原 34×20 视觉。
            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .semantics {
                role = Role.Switch
                contentDescription = label
                stateDescription = stateDesc
                this.selected = checkedSnapshot
            }
            .clickable { onCheckedChange(!checked) },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(width = 34.dp, height = 20.dp)
                .clip(RoundedCornerShape(10.dp))
                // 选中轨道取一阶金；未选轨道取发丝线槽（旧未选墨线口径）。
                .background(if (checked) Color(palette.gold1) else Color(palette.strokeHairline))
                .padding(2.dp),
            contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart,
        ) {
            Box(
                Modifier
                    .size(16.dp)
                    .clip(RoundedCornerShape(8.dp))
                    // 未选拇指取二级文字色：旧次阶墨在新皮肤的对应槽。
                    .background(if (checked) ComponentTokens.brandGold else Color(palette.textSecondary)),
            )
        }
    }
}

/** 章节入口：外部浏览器 / 应用内 WebView 打开源章节（旧菜单章节点击行为）。 */
private fun openChapter(context: Context, menu: MangaMenu) {
    val url = menu.chapterUrl
    if (url.isBlank()) return
    if (AppConfig.readUrlInBrowser) {
        context.openUrl(url.substringBefore(",{"))
    } else {
        context.startActivity<WebViewActivity> {
            putExtra("title", menu.chapterName)
            putExtra("url", url)
            val source = ReadManga.bookSource
            putExtra("sourceOrigin", source?.bookSourceUrl)
            putExtra("sourceName", source?.bookSourceName)
            putExtra("sourceType", source?.getSourceType())
        }
    }
}
