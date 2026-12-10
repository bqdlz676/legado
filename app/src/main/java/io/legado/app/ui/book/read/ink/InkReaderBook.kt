package io.legado.app.ui.book.read.ink

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import io.legado.app.help.bubble.contract.Action
import io.legado.app.help.bubble.BubbleCandidate
import io.legado.app.help.candlelight.CandlelightTuning
import io.legado.app.help.chrono.ContextAnchor
import io.legado.app.ui.components.ComponentPalette

/**
 * 阅读页闭环入口（U5-A 对外 Compose 面）。
 *
 * 把 [InkReadController]（分页引擎 / 气泡引擎 / 时空锚接线宿主）与 [InkReaderShell]
 * （手势遮罩 + 气泡层 + 底栏壳）组装到一起：
 *
 * 打开书 → [InkReadController.syncChapterFromReadBook] 从 `model/ReadBook` 回源当前书 / 章、
 * 锚定时空总线与候选年代区间、竖排分页 → 竖排逐字绘制 → 短按字 hitTest 命中 →
 * BubbleResolver.resolve 出气泡；边缘空白翻页走 ReadBook 页 / 章通道；长按不出气泡。
 *
 * 状态源（R5，B4-06）：本件不再把书 / 章标题 / 正文文本流传进控制器；章 / 页 / 进度真值
 * 唯一在 `model/ReadBook`，控制器从 ReadBook 现读、变更写回。宿主 Activity 把
 * 目录 / 朗读 / 更多 / 进度跳转 / 气泡动作 / 候选切换回调接进来；引擎细节不在此层外露。
 *
 * 不变式（归位口径，B4-05 / B4-06）：
 *  - 本件只做装配，不复制控制器的引擎编排 / 缓存 / 裁决逻辑；控制器经 [controller] 槽位
 *    注入，缺省由 [rememberInkReadController] 随 Composition 记住单例，宿主可自定义接管；
 *  - 动作 / 候选回调缺省实现保留：[onBubbleAction] 缺省走 [InkActionDispatcher.dispatch]
 *    单一出口，[onCandidateSelect] 缺省走控制器整词解析重查；
 *  - 空正文 / 空章节由引擎与渲染层兜底，本层不造第二份章文本 / 进度 / 样式状态（R5）；
 *  - Context 只在本 Composable 作用域经 `LocalContext` 读取交分发器，不向控制器外的
 *    全局对象回传 Activity。
 *
 * @param onBubbleAction 气泡动作回调；缺省走 [InkActionDispatcher] 分发到地图 / 人物 /
 *                       纪年 / 关系页。宿主需要自定义接管时传入自己的实现。
 * @param onCandidateSelect 候选切换：候选条目回传宿主，由控制器走整词解析重查回填。
 * @param onFallback 兜底入口回调（"web" 联网 / "notebook" 生字本）；缺省为空操作。
 */
@Composable
fun InkReaderBook(
    onCatalog: () -> Unit,
    onTts: () -> Unit,
    onMenu: () -> Unit,
    onSeek: (Float) -> Unit,
    modifier: Modifier = Modifier,
    controller: InkReadController = rememberInkReadController(),
    onBubbleAction: ((Action) -> Unit)? = null,
    onCandidateSelect: ((BubbleCandidate) -> Unit)? = null,
    onFallback: ((String) -> Unit)? = null,
    /** 选区宿主回写槽：透传给 [InkReaderShell]，缺省为空操作。 */
    onSelectionHostReady: ((InkSelectionHost) -> Unit)? = null,
) {
    val context = LocalContext.current

    // 缺省动作分发：五子类 Action 接对应页 / 卡片；未接通的动作 chip 置灰（见 InkActionDispatcher）。
    // 冻结签名：dispatch(action, context, anchor)，锚点取共享时空总线。
    val actionHandler: (Action) -> Unit = onBubbleAction ?: { action ->
        InkActionDispatcher.dispatch(action, context, ContextAnchor)
    }

    // 缺省候选切换：走控制器整词解析重查回填；宿主需要自定义接管时传入自己的实现。
    val candidateHandler: (BubbleCandidate) -> Unit =
        onCandidateSelect ?: controller::switchCandidate

    // 控制器随 Composition 挂载后从 ReadBook 回源当前章 / 页；
    // 后续章 / 页变化由 ReadBook 回调触发控制器再同步，本效应不另存章文本镜像。
    LaunchedEffect(controller) {
        controller.syncChapterFromReadBook()
    }

    // 首帧参数：偏好必须在 Composition 期**同步**读一次。
    // 否则第一帧会先按 DEFAULT 画暖光 / 暗角，第二帧回灌后才跳成用户存过的值 —— 观感上就是
    // "进书先闪一下标准烛光再变暗"。这里读到的值与随后 `restoreCandle` 回灌进去的值相同，
    // 所以第 2 帧不会有第二次跳变（等价于"首帧就是对的"）。
    val firstFrameCandle = remember(context) { CandlelightStore.readParams(context) }
    val firstFrameAmbience = remember(context) { CandlelightStore.readAmbience(context) }

    // 烛光观感三参数 + 环境光档：进阅读页回灌偏好、读一次系统亮度；之后按值写出。
    // 本块**不碰 InkReadController**（共享热点），键与编解码只在 D20PrefKeys / CandlelightTuning /
    // CandlelightStore 三处；首帧先回灌再开写出，避免把 DEFAULT 覆盖掉用户存过的档。
    val candleState = controller.themeState
    var candleRestored by remember { mutableStateOf(false) }
    // 回灌完成时的"基线串"：只用来判断之后的写是不是**用户真的改了**（D76，见《并发写与覆盖窗口.md》）。
    // 不做"与盘上原串逐字比较"是有意的：原串可能是大写 / 乱序 / 缺段的合法旧串，逐字比会在进页面
    // 时触发一次"规范化写盘"，而 D77 已判定不做首读重写。
    var restoredParamsBaseline by remember { mutableStateOf<String?>(null) }
    var restoredAmbienceBaseline by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(candleState) {
        // 走类型安全读（D74）：同键被写成非 String 时按"没存过"回落，不抛 ClassCastException。
        candleState.restoreCandle(CandlelightStore.readPrefString(context, D20PrefKeys.CANDLELIGHT_PARAMS))
        candleState.restoreAmbience(CandlelightStore.readPrefString(context, D20PrefKeys.CANDLELIGHT_AMBIENCE))
        candleState.setAmbientLevel(CandlelightStore.screenBrightness(context))
        restoredParamsBaseline = CandlelightTuning.encode(candleState.candle)
        restoredAmbienceBaseline = candleState.ambience.name
        candleRestored = true
    }
    // 写穿只在**值真的离开基线**时发生：不然"键缺失 / 坏串 → 回落 DEFAULT"会在进页面那一刻把
    // DEFAULT **当成用户设置写回盘**，从此这个用户就再也拿不到"没存过"的语义（将来改 DEFAULT，
    // 老用户不跟随）。写的是内存现值，不是当初读到的那串，所以同进程内不存在 lost-update。
    LaunchedEffect(candleState.candle, candleRestored) {
        if (candleRestored && CandlelightTuning.encode(candleState.candle) != restoredParamsBaseline) {
            CandlelightStore.writeParams(context, candleState.candle)
        }
    }
    LaunchedEffect(candleState.ambience, candleRestored) {
        if (candleRestored && candleState.ambience.name != restoredAmbienceBaseline) {
            CandlelightStore.writeAmbience(context, candleState.ambience)
            restoredAmbienceBaseline = candleState.ambience.name
        }
    }
    // 系统亮度实时回灌（D8-②）：用户下拉调亮度时自适应档要跟着变，否则"自适应"只自适应进页面那一刻。
    // 只监听 SCREEN_BRIGHTNESS 一个键，离开阅读页即注销，不常驻。
    DisposableEffect(context) {
        val resolver = context.contentResolver
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                candleState.setAmbientLevel(CandlelightStore.screenBrightness(context))
            }
        }
        resolver.registerContentObserver(
            Settings.System.getUriFor(Settings.System.SCREEN_BRIGHTNESS),
            false,
            observer,
        )
        onDispose { resolver.unregisterContentObserver(observer) }
    }

    // 主题纸面 / 墨色下发：五档主题的 backgroundArgb / foregroundArgb 原本没有任何消费者
    // （纸面恒画 InkTokens.BG_PAGE），导致"护眼 = 纸白"、暗色/纯黑实际是白底。
    // 这里统一写进引擎 View；null 的两档已在 ReaderTheme 里回填，故不会落到 null 分支。
    //
    // 用 SideEffect 而不是 LaunchedEffect：LaunchedEffect 在组合提交后才启动协程，第一帧画出来
    // 仍是 View 的缺省纸面（`BG_PAGE` 白），暗色 / 纯黑主题进书会**先白闪一帧再变黑**；
    // SideEffect 在本帧绘制前执行，纸面/墨色从第一帧起就是主题色。
    SideEffect {
        val page = controller.pageView
        page.paperArgb = (candleState.theme.backgroundArgb ?: ComponentPalette.BG_PAGE).toInt()
        page.inkArgb = (candleState.theme.foregroundArgb ?: ComponentPalette.TEXT_PRIMARY).toInt()
    }

    InkReaderShell(
        engineView = controller.pageView,
        host = controller,
        bubbleContent = controller.bubbleContent,
        progress = controller.progress,
        pageTick = controller.pageTick,
        scrollTick = controller.scrollTick,
        onCatalog = onCatalog,
        onTts = onTts,
        onMenu = onMenu,
        onSeek = onSeek,
        onBubbleAction = actionHandler,
        onCandidateSelect = candidateHandler,
        onFallback = onFallback ?: {},
        modifier = modifier,
        chromeSegments = controller.chromeSegments,
        // 三参数（亮度 / 暖度 / 暗角）由 D20ThemeState 持有并按主题门禁折算；旧实现喂 DEFAULT_* 常量、
        // 且只认 CANDLELIGHT 一档，纸白 / 护眼实际无光（见 CandlelightOverlay.toCandlelightParams 注释）。
        // 回灌完成前用「Composition 期同步读到的偏好」过同一套门禁，保证首帧就是用户的观感，
        // 不出现"先默认再跳"的闪变；回灌后走状态层唯一出口 candleFor()。
        candlelight = if (candleRestored) {
            controller.themeState.candleFor()
        } else {
            CandlelightTuning.gateWithAmbience(
                params = firstFrameCandle,
                candlelightOn = candleState.theme.showCandlelight,
                vignetteOn = candleState.theme.showVignette,
                ambience = firstFrameAmbience,
                // 首帧环境亮度还不知道（要查系统设置）：按 0（暗环境）取值，
                // 只影响自适应档下"首帧亮一点"，随后 ContentObserver / 回灌立刻纠正。
                ambientLevel = 0f,
            )
        },
        pageBackground = candleState.theme.backgroundArgb,
        onSelectionHostReady = onSelectionHostReady,
    )
}
