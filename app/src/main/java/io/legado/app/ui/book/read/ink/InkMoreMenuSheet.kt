package io.legado.app.ui.book.read.ink

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.FrostPanel
import io.legado.app.ui.components.InkHalfSheet

/**
 * 阅读壳「更多」菜单半屏（条目列表）。
 *
 * 复用壳内既有 [InkHalfSheet] 半屏容器（遮罩 / 金杠 / 圆角 / 弹簧动效单源在组件库），
 * 不新造一套弹层体系。条目：
 *  - 内容编辑：既有承接件 [InkContentEditSheet]（B31）；
 *  - 正文样式：样式滑杆面板 [io.legado.app.ui.book.read.config.ReadStyleConfigPanel]；
 *  - 排版：字号 / 行距 / 段距 / 边距 / 缩进 / 字体 / 对齐面板
 *    [io.legado.app.ui.book.read.TypographyPanelSheet]（X106 挂入）。
 *  - 页眉页脚：章节名 / 书名 / 时间 / 电量、页码 / 进度 / 时间与页边留白面板
 *    [io.legado.app.ui.book.read.headerfooter.HeaderFooterPanelSheet]（X113 挂入）。
 *
 * 本件只做条目陈列与跳转回调，不读 / 写阅读进度、字号、主题等状态；条目点击后由宿主
 * Activity 收口菜单开合并拉起对应面板。文案跟随底栏既有中文常量写法（见 [InkBottomBar]）。
 *
 * @param visible 菜单在场态；false 时不组合遮罩与条目。
 * @param onDismiss 遮罩 / 返回 / 下拉关闭请求。
 * @param onOpenContentEdit 点击「内容编辑」。
 * @param onOpenStyle 点击「正文样式」。
 * @param onOpenTypography 点击「排版」。
 * @param onOpenHeaderFooter 点击「页眉页脚」。
 * @param onOpenPaint 点击「画板」：拉起既有墨板宿主 [io.legado.app.ui.main.PaintActivity]；
 *   不传回调时该行不进入组合树，既有条目行为不变。
 * @param onAddBookmark 点击「加书签」：拉起宿主书签写入链；同处重复点按由宿主判重；
 *   不传回调时该行不进入组合树，既有条目行为不变。
 * @param onOpenReadAloud 点击「朗读设置」：拉起宿主 service 链朗读半屏（B 系
 *   `ReadAloud` / `BaseReadAloudService` 链，不接 X74 独立桥件）；不传回调时该行不进入组合树。
 */
@Composable
fun InkMoreMenuSheet(
    visible: Boolean,
    onDismiss: () -> Unit,
    onOpenContentEdit: () -> Unit,
    onOpenStyle: () -> Unit,
    onOpenTypography: () -> Unit,
    onOpenHeaderFooter: () -> Unit,
    onOpenPageTurn: (() -> Unit)? = null,
    onOpenPaint: (() -> Unit)? = null,
    // 加书签：可选条目；回调拉起宿主书签写入链（同处重复点按由宿主判重）。
    onAddBookmark: (() -> Unit)? = null,
    // 朗读设置：可选条目；回调拉起宿主 service 链朗读半屏（不接 X74 独立引擎桥件）。
    onOpenReadAloud: (() -> Unit)? = null,
) {
    if (!visible) return

    // W8：菜单分组与条目文案全部收口 strings，随系统语言切换；不在组合树里写死中文。
    val appearanceTitle = stringResource(R.string.more_menu_section_appearance)
    val bodyStyleLabel = stringResource(R.string.reader_body_style)
    val typographyLabel = stringResource(R.string.more_menu_typography)
    val headerFooterLabel = stringResource(R.string.more_menu_header_footer)
    val pageTurnLabel = stringResource(R.string.more_menu_page_turn)
    val toolsTitle = stringResource(R.string.more_menu_section_tools)
    val contentEditLabel = stringResource(R.string.more_menu_content_edit)
    val paintLabel = stringResource(R.string.more_menu_paint)
    val addBookmarkLabel = stringResource(R.string.more_menu_add_bookmark)
    val pageTitle = stringResource(R.string.more_menu_section_page)
    val readAloudLabel = stringResource(R.string.aloud_config)

    // 返回键层级裁决：菜单在场先关菜单，不落到 Activity 退出阅读（与 InkContentEditSheet 同口径）。
    BackHandler(enabled = visible) { onDismiss() }

    InkHalfSheet(
        visible = visible,
        onDismiss = onDismiss,
        dialog = true,
        content = {
            // X56 菜单面板磨砂：复用组件库 FrostPanel（frostGlass 真实层模糊 + 暖金 1dp 描边），
            // 不另写半透明纯色冒充磨砂。
            FrostPanel(
                shape = RoundedCornerShape(ComponentTokens.sheetRadius),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    // A-11：条目按「外观样式 / 工具 / 书页」分节，层级替代平铺长串。
                    D20SectionTitle(appearanceTitle)
                    MenuRow(label = bodyStyleLabel, onClick = onOpenStyle)
                    MenuRow(label = typographyLabel, onClick = onOpenTypography)
                    MenuRow(label = headerFooterLabel, onClick = onOpenHeaderFooter)
                    // 翻页方式条目：可选入口；宿主不传回调时该行不进入组合树，既有四行行为不变。
                    if (onOpenPageTurn != null) {
                        MenuRow(label = pageTurnLabel, onClick = onOpenPageTurn)
                    }

                    D20SectionTitle(toolsTitle)
                    MenuRow(label = contentEditLabel, onClick = onOpenContentEdit)
                    // 画板总入口：可选条目；回调拉起既有墨板宿主，图标取 ReaderAction.PAINT 映射。
                    // 为什么挂这里：阅读壳顶/底栏本轮无画板槽位，更多菜单是壳内既有条目陈列层，不新造画板界面。
                    if (onOpenPaint != null) {
                        MenuRow(
                            label = paintLabel,
                            iconRes = ReaderActionIcons.iconFor(ReaderAction.PAINT),
                            iconDescription = ReaderActionLabels.labelFor(ReaderAction.PAINT),
                            onClick = onOpenPaint,
                        )
                    }
                    // 加书签：可选条目；纯文字行，与内容编辑 / 正文样式同口径
                    // （本轮不扩 ReaderAction 枚举与图标槽，图标口径见决议表「单 1」1.3 节）。
                    if (onAddBookmark != null) {
                        MenuRow(label = addBookmarkLabel, onClick = onAddBookmark)
                    }

                    D20SectionTitle(pageTitle)
                    // 朗读设置：可选条目；纯文字行，与加书签同口径；回调拉起宿主 service 链朗读半屏。
                    if (onOpenReadAloud != null) {
                        MenuRow(label = readAloudLabel, onClick = onOpenReadAloud)
                    }
                }
            }
        },
    )
}

/** 菜单条目行：墨触基类 [InkIconButton] 全宽铺满，文案口径同底栏 BarAction。 */
@Composable
private fun MenuRow(
    label: String,
    onClick: () -> Unit,
    iconRes: Int? = null,
    iconDescription: String? = null,
) {
    InkIconButton(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // 可选前置图标：内容编辑 / 样式等纯文字行 iconRes=null，行为与既有口径一致；
            // 画板行挂 PAINT 铅笔图标，tint 取文字主色档，不另立色值。
            if (iconRes != null) {
                Image(
                    painter = painterResource(iconRes),
                    colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(InkTokens.textPrimary),
                    contentDescription = iconDescription,
                    modifier = Modifier.size(18.dp),
                )
            }
            BasicText(
                text = label,
                style = TextStyle(
                    fontFamily = InkFonts.composeFamily,
                    fontSize = ComponentTokens.fontSize15,
                    color = InkTokens.textPrimary,
                ),
            )
        }
    }
}
