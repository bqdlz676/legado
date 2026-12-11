package io.legado.app.ui.book.read.ink

import android.view.ViewGroup
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import io.legado.app.ui.book.read.page.ContentTextView
import io.legado.app.ui.book.read.page.provider.ChapterProvider

/**
 * 引擎文字面（B4-07，路线 C：引擎层原生 View + 特效层 Compose）。
 *
 * 图层口径（R6 自底向上）：纸面底色之下为本层；本层是 `AndroidView(ContentTextView)`，
 * 透明背景只画字，Compose 层不重绘文字。页对象由宿主出页缝 [ReaderShellHost.currentTextPage]
 * 从 ReadBook 唯一状态源现取，update 内交 [ContentTextView.setContent] 上屏；壳内不开
 * 第二份页文本 / 页序（R5）。
 *
 * 尺寸桥接（设计件 §三.3）：`layoutParams` 宽高填充满 Compose 约束；内边距取
 * [ChapterProvider] 引擎期望的 paddingTop / paddingBottom / paddingLeft / paddingRight，
 * 保证断行宽高与引擎口径一致。手势不在本层消费：View 不注册点击 / 触摸，交互全走 Compose
 * 遮罩层判定后转发。
 *
 * 空态兜底：[ReaderShellHost.textPageState] 归类为非就绪态时，本层叠一层明确空态文案，
 * 不崩、不白屏；四类边界的归类口径见 [InkTextPageState]。
 *
 * @param host 壳 ↔ 宿主桥接实现，出页 / 状态缝唯一入口。
 * @param pageTick 翻页计数：变化即重取出页缝刷新上屏页（与控制器 pageTick 同源）。
 */
@Composable
fun InkTextPageSurface(
    host: ReaderShellHost,
    pageTick: Int,
    modifier: Modifier = Modifier,
    /** 排版失败态的重试出口；null 时只给文案不给按钮（宿主未接时不留死按钮）。 */
    onRetry: (() -> Unit)? = null,
) {
    // 翻页 / 进章后按最新页序重取状态；页对象本身仍在 update 内出页缝现取，不在此缓存文本。
    val state = remember(host, pageTick) { host.textPageState() }
    val hint = InkEmptyStates.hintFor(state)
    // 整页朗读锚点：视障用户滑读时先听到「第 3 页，共 12 页」，才知道自己在哪一页；
    // 只挂一次、只报页序不报章名，避免每次翻页重复念章节标题。
    val pageA11y = (state as? InkTextPageState.Ready)?.let {
        InkA11y.announcePage(it.pageIndex, it.pageCount)
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .semantics(mergeDescendants = false) {
                if (pageA11y != null) contentDescription = pageA11y
            },
    ) {
        AndroidView(
            factory = { ctx ->
                ContentTextView(ctx, null).apply {
                    // 主视图：尺寸变化时由 View 回写 ChapterProvider 可视区口径（对齐旧壳 isMainView 口径）。
                    isMainView = true
                    // 文字面只绘制引擎页，不抢手势；点击 / 长按 / 滑动全由 Compose 遮罩层判定。
                    isClickable = false
                    // 透明背景：纸面底色由下层 Compose 纸面层承担，本层不画底。
                    setBackgroundColor(android.graphics.Color.TRANSPARENT)
                }
            },
            update = { view ->
                view.layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                // 内边距对齐引擎排版期望值，断行宽高与 ChapterProvider 口径一致。
                view.setPadding(
                    ChapterProvider.paddingLeft,
                    ChapterProvider.paddingTop,
                    ChapterProvider.paddingRight,
                    ChapterProvider.paddingBottom,
                )
                host.currentTextPage()?.let(view::setContent)
            },
            modifier = Modifier.fillMaxSize(),
        )

        if (hint != null) {
            // 四态各有独立文案（不共用「内容为空」一句）：用户看到的第一句话必须能区分
            // 「没打开书 / 章在载 / 章真的空 / 排版没出页」，否则四条边界在用户眼里是同一条。
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                BasicText(
                    text = hint.title,
                    style = TextStyle(
                        fontFamily = InkFonts.composeFamily,
                        fontSize = 14.sp,
                        color = InkTokens.TEXT_SECONDARY,
                    ),
                )
                Spacer(Modifier.height(6.dp))
                BasicText(
                    text = hint.detail,
                    style = TextStyle(
                        fontFamily = InkFonts.composeFamily,
                        fontSize = 12.sp,
                        color = InkTokens.TEXT_SECONDARY.copy(alpha = 0.75f),
                    ),
                )
                if (hint.retryable && onRetry != null) {
                    Spacer(Modifier.height(10.dp))
                    // 重试入口必须是 ≥48dp 的可点区（长计划 N-045 残留项）：文案只有两个字，
                    // 视觉尺寸不变但可点区撑到 48dp，避免拇指点空；Role.Button 让 TalkBack 念「按钮」。
                    Box(
                        modifier = Modifier
                            .sizeIn(
                                minWidth = InkTokens.MIN_TOUCH_TARGET_DP,
                                minHeight = InkTokens.MIN_TOUCH_TARGET_DP,
                            )
                            .clickable(onClick = onRetry)
                            .semantics {
                                role = Role.Button
                                contentDescription = InkA11y.A11Y_RETRY
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        BasicText(
                            text = "重试",
                            style = TextStyle(
                                fontFamily = InkFonts.composeFamily,
                                fontSize = 13.sp,
                                color = InkTokens.TEXT_ACCENT,
                            ),
                        )
                    }
                }
            }
        }
    }
}
