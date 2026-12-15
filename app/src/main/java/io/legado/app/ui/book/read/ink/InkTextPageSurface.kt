package io.legado.app.ui.book.read.ink

import android.view.ViewGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
 * @param aloudSpanStart 朗读字位（页内相对偏移）：非空即按引擎原生口径置 `isReadAloud`，
 *        行 / 列变色由 `TextLine` / `TextColumn` 既有通道自绘；null 表示清标志（非朗读态）。
 */
@Composable
fun InkTextPageSurface(
    host: ReaderShellHost,
    pageTick: Int,
    modifier: Modifier = Modifier,
    aloudSpanStart: Int? = null,
) {
    // 翻页 / 进章后按最新页序重取状态；页对象本身仍在 update 内出页缝现取，不在此缓存文本。
    val state = remember(host, pageTick) { host.textPageState() }
    // X63：空态文案跟随当前预设次阶色，深色底上不残留浅褐字。
    val palette = LocalD20Palette.current

    Box(modifier = modifier.fillMaxSize()) {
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
                // 朗读高亮（D3）：先按朗读字位置 / 清引擎原生 isReadAloud，再上屏，
                // 颜色由 TextLine / TextColumn 既有 drawColor 通道出，不另叠覆盖层。
                host.currentTextPage()?.let { page ->
                    if (aloudSpanStart != null) {
                        page.upPageAloudSpan(aloudSpanStart)
                    } else {
                        page.removePageAloudSpan()
                    }
                    view.setContent(page)
                }
            },
            modifier = Modifier
                .fillMaxSize()
                // 无障碍读法收口到 InkA11y。就绪态：页序 1 起、章名缺失退化为纯页序，与底部进度同口径。
                // 非就绪态：底层文字面整体清出语义树（clearAndSetSemantics 连子节点一并摘除），
                // 空态叠层（标题 + 说明）是唯一朗读来源，避免底层空态描述与叠层文案被念两遍。
                .then(
                    if (state is InkTextPageState.Ready) {
                        Modifier.semantics {
                            contentDescription = InkA11y.pageDescription(
                                chapterTitle = host.chapterTitle(),
                                pageIndex = state.pageIndex,
                                pageCount = state.pageCount,
                            )
                        }
                    } else {
                        Modifier.clearAndSetSemantics {}
                    }
                ),
        )

        if (state !is InkTextPageState.Ready) {
            // 空态文案唯一出处：InkEmptyStates（标题 + 说明两行），不在此处另写死文案。
            val hint = InkEmptyStates.hintFor(state) ?: InkEmptyStates.fallback(state)
            // 两行分字号：标题略大于说明，说明用纸面次要色；行距放宽，避免两行挤成一块。
            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                BasicText(
                    text = hint.title,
                    style = TextStyle(
                        fontFamily = InkFonts.composeFamily,
                        fontSize = 15.sp,
                        color = palette.ink,
                    ),
                )
                BasicText(
                    text = hint.detail,
                    style = TextStyle(
                        fontFamily = InkFonts.composeFamily,
                        fontSize = 12.5.sp,
                        color = palette.muted,
                    ),
                )
            }
        }
    }
}
