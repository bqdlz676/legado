package io.legado.app.ui.book.read.ink

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.legado.app.help.HighlightStyles
import io.legado.app.ui.components.ComponentTokens

/**
 * 选区 / 高亮层（N05 的可见面）：把 [InkSelectionHost] 的草稿、渲染带、字位框落到屏上，
 * 并提供「选区确认菜单」与「已有高亮动作菜单」两个真实可点入口。
 *
 * 图层口径（R6）：
 *  - 高亮带 + 选区手柄：交 [InkSelectionOverlay]（Canvas，不注册指针输入，不吃点击）；
 *  - 两个菜单：本层自绘（foundation 文本 + 墨触底色，不引 material3，不做 ripple），
 *    只列**已接线**的条目——样式 / 批注 / 复制 / 删除 / 取消（批注面板见 [InkNoteDialog]）；
 *    仍未接线的「生成规则」不在本版出现（宁缺不假，见桶内《未闭合并原因.md》③）；
 *  - 菜单态不画全屏遮罩，不拦截正文点击：只有菜单自身区域吃点击；
 *    **批注面板打开时除外**——面板下垫一层全屏遮罩，点面板外只关面板（W9-C F2）。
 *
 * @param host 选区宿主（真值在 `ReadBook`，本层只读快照 + 转发命令）。
 * @param bottomInset 底栏高度，菜单贴着底栏上沿 12dp 出现，避免与 60dp 底栏叠压。
 * @param chromeFooterInset 页眉页脚线占用的额外底部高度（页脚行高上限）。默认 0.dp，
 *   待 `InkChromeMetrics` 暴露行高后由壳传入即生效，不必再改本件（接缝 S6/063）。
 */
@Composable
fun InkSelectionLayer(
    host: InkSelectionHost,
    modifier: Modifier = Modifier,
    bottomInset: Dp = InkTokens.BOTTOM_BAR_HEIGHT,
    chromeFooterInset: Dp = 0.dp,
    topSafePx: Dp = 0.dp,
) {
    // 状态读取放在组合期：draft / editingHighlight 是 mutableStateOf，变化即重组。
    val draft = host.draft
    val editing = host.editingHighlight
    val bands = host.bands()
    val context = LocalContext.current
    // 批注面板开关：真值在宿主（`host.notePanelOpen`），这样返回键与手势入口都看得见它。
    val noteOpen = host.notePanelOpen
    // 样式面板开关（W3-A）：编辑态下点「样式」展开色板，点色块即套用并收起。
    // 键带编辑目标：换目标 / 换章后色板自动收起，不会在下一个高亮上莫名弹着（W16-B STATE-06）。
    var styleOpen by remember(editing?.time) { mutableStateOf(false) }

    // 菜单贴哪边（旧面 TextActionMenu 口径：按选区在屏上/下半屏反着贴）：
    // 选区在下半屏 → 菜单贴顶（并让开安全区）；在上半屏 → 贴底（并让开底栏与页脚）。
    // 之前固定贴底，选区在页脚附近时菜单会压住选区，用户看不见自己选了什么（W14-A D-1）。
    val screenHeightPx = with(LocalDensity.current) {
        LocalConfiguration.current.screenHeightDp.dp.toPx()
    }
    // 编辑态（点中已有高亮）也按高亮首字框判向：否则底部高亮被固定贴底的菜单压住（W13-A M2）。
    val anchorY = draft?.let { host.boxFor(it.start.offset) }?.center?.y
        ?: editing?.let { host.boxFor(host.bodyOffsetOf(it)) }?.center?.y
    // 起点在上半屏、但选区很长一直压到屏底菜单带时也要贴顶，否则菜单压住末行（旧面 TextActionMenu
    // 有「跨度 > 500px 强制贴顶」兜底，这里是它的等价判据：末端落进菜单占位带即贴顶）。
    val endBox = draft?.let { d ->
        val last = d.start.offset + (d.length - 1).coerceAtLeast(0)
        host.boxFor(last)
    }
    val menuReservePx = with(LocalDensity.current) { MENU_RESERVE_DP.toPx() }
    val menuAtTop = anchorY != null && (
        anchorY > screenHeightPx / 2f ||
            (endBox != null && endBox.bottom > screenHeightPx - menuReservePx)
        )
    val menuAlign = if (menuAtTop) Alignment.TopCenter else Alignment.BottomCenter
    val menuPadding = if (menuAtTop) {
        Modifier.padding(top = topSafePx + MENU_GAP)
    } else {
        Modifier.padding(bottom = bottomInset + chromeFooterInset + MENU_GAP)
    }

    InkSelectionOverlay(
        draft = draft,
        bands = bands,
        rectsFor = { start, endExclusive -> host.rectsFor(start, endExclusive) },
        anchorRect = { offset -> host.boxFor(offset) },
        tone = host.pageTone(),
        candlelight = host.candlelight,
        modifier = modifier.fillMaxSize(),
    )

    // 拖柄（W2-A）：只在选区在场时挂载。每个柄是 2×命中半径 的小热区 Box，
    // 命中盒外的手指事件不落在本节点上，翻页/滑动照旧；盒内拖动才消费并转 dragStartTo/dragEndTo。
    if (draft != null) {
        InkSelectionDragHandles(host = host, modifier = modifier.fillMaxSize())
    }

    Box(modifier = modifier.fillMaxSize()) {
        when {
            // 1) 选区在场：粒度切换条 + 确认高亮 / 复制摘录 / 取消。
            draft != null -> Column(
                modifier = Modifier
                    .align(menuAlign)
                    .then(menuPadding),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                InkLevelSwitch(
                    current = draft.level,
                    onPick = { level -> host.resnap(level) },
                )
                Spacer(Modifier.height(MENU_GAP))
                SelectionMenuBar(
                    entries = listOf(
                        "高亮" to { host.confirm() },
                        // 跨页：选区贴到本页末字后翻页再点本项，即可把选区延到新页页尾。
                        "选到页尾" to { host.extendToCurrentPageEnd() },
                        "复制" to {
                            copyToClipboard(context, host.clipText(ClipFormat.PLAIN))
                            host.cancel()
                        },
                        "取消" to { host.cancel() },
                    ),
                )
            }

            // 2) 已有高亮被点中：样式面板（按需展开） + 样式 / 批注 / 复制 / 删除 / 关闭。
            editing != null -> Column(
                modifier = Modifier
                    .align(menuAlign)
                    .then(menuPadding),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (styleOpen) {
                    InkStylePanel(
                        styles = HighlightStyles.presets,
                        selected = host.lastStyle(),
                        onPick = { style ->
                            host.applyStyle(editing, style)
                            styleOpen = false
                        },
                        onDismiss = { styleOpen = false },
                    )
                    Spacer(Modifier.height(MENU_GAP))
                }
                SelectionMenuBar(
                    entries = listOf(
                        "样式" to { styleOpen = !styleOpen },
                        "批注" to { host.openNotePanel() },
                        "复制" to {
                            copyToClipboard(context, host.clipText(ClipFormat.WITH_SOURCE, editing.bookText))
                            host.cancel()
                        },
                        "删除" to { host.delete(editing) },
                        "关闭" to { host.cancel() },
                    ),
                )
            }
        }
    }

    // 批注面板（W2-B）：叠在本层最上；编辑目标被清空时立刻不再渲染。
    if (noteOpen && editing != null) {
        // 面板外遮罩：点面板以外任何位置只关面板，不新建选区、不换编辑目标（W9-C F2）。
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) { detectTapGestures { host.closeNotePanel() } },
        )
        InkNoteDialog(host = host, onDismiss = { host.closeNotePanel() })
    }
}

/** 菜单条目：文案 + 动作；顺序即展示顺序。 */
@Composable
private fun SelectionMenuBar(
    entries: List<Pair<String, () -> Unit>>,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .background(InkTokens.BG_SURFACE, RoundedCornerShape(MENU_CORNER))
            .padding(horizontal = 6.dp, vertical = 4.dp),
    ) {
        entries.forEach { (label, action) ->
            BasicText(
                text = label,
                modifier = Modifier
                    // 菜单是可点按钮：给读屏 Role.Button + 文案描述（否则 TalkBack 只念一段文字）。
                    .semantics {
                        role = Role.Button
                        contentDescription = label
                    }
                    .clickable { action() }
                    // 横向 10dp 而非 14dp：320dp 宽 + 1.3x 字号时 5 项 5×(2×18.2+28)=334dp 会溢出，
                    // 收到 20dp 内边距后为 5×(2×18.2+20)+12=294dp，仍在 320dp 内（W13-A 专项 a）。
                    .padding(horizontal = 10.dp, vertical = 15.dp),
                style = TextStyle(
                    fontFamily = InkFonts.composeFamily,
                    fontSize = ComponentTokens.fontSize14,
                    color = InkTokens.TEXT_PRIMARY,
                ),
            )
        }
    }
}

/** 摘录入剪贴板；系统服务缺失时静默（不抛、不崩）。 */
private fun copyToClipboard(context: Context, text: String) {
    if (text.isEmpty()) return
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    manager.setPrimaryClip(ClipData.newPlainText("luowen-highlight", text))
}

/** 菜单与底栏间距（dp）。 */
private val MENU_GAP: Dp = 12.dp

/**
 * 菜单占位带高度估算（粒度条 56 + 间距 12 + 菜单 57.6 + 间距 12 + 底栏 60，取整 200dp）。
 * 用于判断「选区末端是否已压到菜单带」，从而强制菜单贴顶。
 */
private val MENU_RESERVE_DP: Dp = 200.dp

/** 菜单圆角（dp，取组件阶梯 PILL/卡片之间的小圆角，不引新 token）。 */
private val MENU_CORNER: Dp = 8.dp
