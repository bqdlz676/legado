package io.legado.app.ui.book.read.ink

import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.page.ReaderDetailKind
import io.legado.app.ui.book.read.page.ReaderDetailRequest
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui2.typo.typeface.TypographyTokens
import io.legado.app.ui.components.HalfSheetAnchors
import io.legado.app.ui.components.HalfSheetFallback
import io.legado.app.ui.components.InkHalfSheet
import io.legado.app.ui.main.PersonRouteActivity
import kotlinx.coroutines.delay

/**
 * 阅读页点字详情半屏覆盖层（B1 接线；B21 补两段式离场）。
 *
 * 宿主 View（ContentTextView）把命中结果打包成 [ReaderDetailRequest] 经状态持有者灌入；
 * 本覆盖层按入口类型分派人物 / 纪年 / 字词 / 地名四个独立调用点，各自渲染统一自绘
 * [InkHalfSheet]（`dialog = true` 跨窗口覆盖层模式，适配阅读页 AndroidView 宿主）。
 *
 * 铁律（切片-11 §5.4）：覆盖层只读宿主内容，不滚动正文、不改写选中 / 下划线；
 * 开合前后快照由 [ReaderSheetState] 采集比对。本层不套 MaterialTheme、不取
 * Material colorScheme、不用 ripple / elevation；颜色只引 [ComponentTokens]。
 *
 * 〔B21 两段式关闭〕关闭不立即摘子树：[ReaderSheetState.dismiss] 后离场守卫保留原
 * 请求、`visible=false` 播组件内离场动画；本覆盖层按保留请求继续组合，待离场动画
 * 收束（遮罩 [HalfSheetAnchors.MASK_DURATION_MS] + Sheet [HalfSheetAnchors.RISE_DURATION_MS]，
 * 组件内顺序播放）后回调 [ReaderSheetState.finishExitAnimation] 清空保留请求，子树摘除。
 * 摘除时机以组件自有动画时长为等效延时依据，不写「立即摘」。
 *
 * @param state 状态持有者；离场收束后无保留请求时覆盖层整体不组合。
 * @param onDismiss 关闭回调；宿主据此采关闭后快照并收口覆盖层。
 * @param onLinkSelected 分区行点击回传的非人物跳转 query；`person:` 前缀人物链接由本覆盖层
 *        经 [handleSheetLink] 本地拦截就地换人，不外抛此回调；其余三类 Sheet 既有链路不变。
 */
@Composable
fun ReaderSheetOverlay(
    state: ReaderSheetState,
    onDismiss: () -> Unit,
    onLinkSelected: (String) -> Unit = {},
) {
    // 组合判断唯一事实源是离场闸 [ReaderSheetState.isComposed]（OPEN / EXITING 保留子树，
    // REMOVED 摘除）；exitRequest 只是离场段渲染内容槽，不再承担组合判据。
    if (!state.isComposed) return
    val request = state.exitRequest ?: return
    val visible = state.exitVisible

    // 一级：点字详情半屏在场（state.isOpen 为真）→ 返回键先走既有离场通道收口半屏，
    // 不落到 Activity 退出阅读。对照旧壳 ReadBookActivity.kt:670-674「弹层可见先关弹层」层级；
    // 判据取状态层真实开合位 ReaderSheetState.isOpen；离场段 isOpen=false，不二次拦截。
    BackHandler(enabled = state.isOpen) { onDismiss() }

    // 离场段：等效延时对齐组件内离场动画总时长（遮罩 + Sheet 顺序播放），收束后再摘子树。
    // InkHalfSheet 契约未暴露动画完成回调，按锚点卡允许的「等效延时」口径收口；时长只引
    // 组件自有常量，不在本层另造魔法数。
    LaunchedEffect(state.isExiting) {
        if (state.isExiting) {
            delay((HalfSheetAnchors.MASK_DURATION_MS + HalfSheetAnchors.RISE_DURATION_MS).toLong())
            state.finishExitAnimation()
        }
    }

    // 四个 body 调用点统一走同一分派口：人物前缀本地切人，行迹前缀拉起全屏地图，
    // 其余 query 照旧外抛；不许只接 PERSON 一处导致纪年 / 字词 / 地名三类回归。
    val context = LocalContext.current
    val handleLink: (String) -> Unit = { link ->
        handleSheetLink(link, request, state, onLinkSelected, context)
    }

    when (request.kind) {
        ReaderDetailKind.PERSON -> PersonSheetBody(request, visible, onDismiss, handleLink)
        ReaderDetailKind.YEAR -> YearSheetBody(request, visible, onDismiss, handleLink)
        ReaderDetailKind.CHAR -> CharSheetBody(request, visible, onDismiss, handleLink)
        ReaderDetailKind.PLACE -> PlaceSheetBody(request, visible, onDismiss, handleLink)
    }
}

/**
 * 行点击本地分派（Q-826）：链接以 [PERSON_LINK_PREFIX] 开头 = 人物主键链接，构造新 PERSON
 * 请求交 [ReaderSheetState.switchPerson] 保持开窗就地换人；其余 query 原样回传外部
 * [onLinkSelected]，第二 / 第三 / 第四类 Sheet 的既有行为零改动。
 *
 * 取名依据：链接载荷只编码主键，既有 `PersonSheetSectionList` 回调只透传 link、不透出行内
 * 展示文本，故按主键回查档案取名；档案查不到时按 [DefaultPersonSheetResolver.displayNameOf]
 * 同口径兜底「人物#」+ 主键尾 6 位，不凭姓名猜身份。`bookId` / `chapterId` / `source`
 * 沿用当前请求；`excerpt` / `detail` 显式置空：①段「本段行为」采集自点字当下段落，
 * 就地切人未重采摘录，不沿用前任摘录（避免拿 A 的证据讲 B），新人无采集数据时①段按既有
 * 空段省略口径自然消失；非 OPEN 态下 [ReaderSheetState.switchPerson] 内部直接 return，本层不另判。
 */
private fun handleSheetLink(
    link: String,
    request: ReaderDetailRequest,
    state: ReaderSheetState,
    onLinkSelected: (String) -> Unit,
    context: Context,
) {
    // ④b 一生行迹前缀：拉起全屏地图页；主键 / 称呼沿当前请求回填，不凭姓名猜身份。
    if (link.startsWith(ROUTE_LINK_PREFIX)) {
        launchRouteActivity(link, request, context)
        return
    }
    if (!link.startsWith(PERSON_LINK_PREFIX)) {
        onLinkSelected(link)
        return
    }
    val pid = link.removePrefix(PERSON_LINK_PREFIX)
    // 空主键按「空串不可点」契约本不该挂手势；防御性回落外抛，不崩、不留空白态。
    if (pid.isBlank()) {
        onLinkSelected(link)
        return
    }
    val displayName = runCatching { DefaultPersonSheetResolver.displayNameOf(pid) }
        .getOrNull()
        ?.takeIf { it.isNotBlank() }
        ?: "人物#${pid.takeLast(6)}"
    val next = ReaderDetailRequest(
        kind = ReaderDetailKind.PERSON,
        token = displayName,
        personId = pid,
        bookId = request.bookId,
        chapterId = request.chapterId,
        source = request.source,
        // 切人不沿用前任本段摘录 / 小传：双字段显式置空，①段按新人物无采集数据自然省略；
        // 采集链路未随就地切人接通，不拿前任证据讲新人，也不凑出场表文本充本段行为。
        excerpt = "",
        detail = "",
    )
    state.switchPerson(next)
}

/**
 * 行迹链接 → 全屏地图页。载荷两种：`route:<主键>` 与 `route:name:<称呼回退>`；
 * 称呼沿当前请求 token 回填。主键与称呼同时为空（防御性坏链）不外抛 Activity，直接回落。
 */
private fun launchRouteActivity(
    link: String,
    request: ReaderDetailRequest,
    context: Context,
) {
    val payload = link.removePrefix(ROUTE_LINK_PREFIX)
    var personId: String? = request.personId?.takeIf { it.isNotBlank() }
    var name = request.token.trim()
    if (payload.startsWith("name:")) {
        name = payload.removePrefix("name:").trim()
        personId = null
    } else if (payload.isNotBlank()) {
        personId = payload
    }
    if (personId.isNullOrBlank() && name.isBlank()) return
    val intent = Intent(context, PersonRouteActivity::class.java).apply {
        putExtra(PersonRouteActivity.EXTRA_PERSON_ID, personId)
        putExtra(PersonRouteActivity.EXTRA_NAME, name)
    }
    context.startActivity(intent)
}

/** 人物 Sheet 调用点（切片-11 §5.2 五段固定顺序；装配走纯函数 [buildPersonSheetSections]，渲染层只列表）。 */
@Composable
private fun PersonSheetBody(
    request: ReaderDetailRequest,
    visible: Boolean,
    onDismiss: () -> Unit,
    onLinkSelected: (String) -> Unit,
) {
    // 装配在非 Composable 纯函数内完成（可补 JVM 单测）；此处只持有分区列表喂给渲染层。
    val sections = buildPersonSheetSections(request, DefaultPersonSheetResolver)
    InkHalfSheet(
        visible = visible,
        onDismiss = onDismiss,
        dialog = true,
        title = request.token,
        source = request.source,
        onLinkSelected = onLinkSelected,
        content = {
            if (sections.isEmpty()) {
                BasicText(
                    text = HalfSheetFallback.MISSING_TEXT,
                    style = TextStyle(
                        color = ComponentTokens.textTertiary,
                        fontSize = ComponentTokens.fontSize14,
                        fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
                    ),
                )
            } else {
                PersonSheetSectionList(sections, onLinkSelected)
            }
        },
    )
}

/** 纪年 / 干支 Sheet 调用点：公元对照、干支、距今与多政权对照正文落自定义槽。 */
@Composable
private fun YearSheetBody(
    request: ReaderDetailRequest,
    visible: Boolean,
    onDismiss: () -> Unit,
    onLinkSelected: (String) -> Unit,
) {
    InkHalfSheet(
        visible = visible,
        onDismiss = onDismiss,
        dialog = true,
        title = request.token,
        source = request.source,
        onLinkSelected = onLinkSelected,
        content = { DetailBodyLines(request) },
    )
}

/** 字词 / 典故 Sheet 调用点（切片-11 §5.3 四段固定顺序；装配走纯函数 [buildCharSheetSections]，渲染层只列表）。 */
@Composable
private fun CharSheetBody(
    request: ReaderDetailRequest,
    visible: Boolean,
    onDismiss: () -> Unit,
    onLinkSelected: (String) -> Unit,
) {
    // 装配在非 Composable 纯函数内完成（可补 JVM 单测）；此处只持有分区列表喂给渲染层。
    val resolver = DefaultCharSheetResolver(LocalContext.current)
    val sections = buildCharSheetSections(request, resolver)
    // ⑤ 字源入口挂既有四段之后；灌库单把 EmptyEtymologySource 换成真实字形出口。
    val etymology = etymologySection(EmptyEtymologySource, request.token)
    var showEtymology by remember { mutableStateOf(false) }
    if (showEtymology) {
        EtymologyCanvasScreen(token = request.token, onBack = { showEtymology = false })
    }
    InkHalfSheet(
        visible = visible,
        onDismiss = onDismiss,
        dialog = true,
        title = request.token,
        source = request.source,
        onLinkSelected = onLinkSelected,
        content = {
            CharSheetSectionList(
                sections = sections + etymology,
                onEtymologyEntry = { showEtymology = true },
            )
        },
    )
}

/** 地名 Sheet 调用点：沿革正文 + 同名候选列表；候选行点击回传裸 query 交宿主重查。 */
@Composable
private fun PlaceSheetBody(
    request: ReaderDetailRequest,
    visible: Boolean,
    onDismiss: () -> Unit,
    onLinkSelected: (String) -> Unit,
) {
    InkHalfSheet(
        visible = visible,
        onDismiss = onDismiss,
        dialog = true,
        title = request.token,
        source = request.source,
        onLinkSelected = onLinkSelected,
        content = { DetailBodyLines(request) },
    )
}

/**
 * 自定义正文槽：摘录（人物入口）+ 释义 / 沿革 / 对照正文逐行渲染；无载字段出
 * [HalfSheetFallback.MISSING_TEXT] 占位，不留空白态。地名同名候选附在正文之后。
 */
@Composable
private fun DetailBodyLines(request: ReaderDetailRequest) {
    val lines = buildList {
        if (request.excerpt.isNotBlank()) add(request.excerpt.trim())
        addAll(
            request.detail.lineSequence()
                .map { it.trim() }
                .filter { it.isNotEmpty() },
        )
    }
    Column(
        modifier = Modifier.padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (lines.isEmpty()) {
            BasicText(
                text = HalfSheetFallback.MISSING_TEXT,
                style = TextStyle(
                    color = ComponentTokens.textTertiary,
                    fontSize = ComponentTokens.fontSize14,
                    fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
                ),
            )
        } else {
            lines.forEach { line ->
                BasicText(
                    text = line,
                    style = TextStyle(
                        color = ComponentTokens.textPrimary,
                        fontSize = ComponentTokens.fontSize16,
                        fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
                        lineHeight = 26.sp,
                    ),
                )
            }
        }
        if (request.placeOthers.isNotEmpty()) {
            request.placeOthers.forEach { other ->
                BasicText(
                    text = "同名 · $other",
                    style = TextStyle(
                        color = ComponentTokens.textSecondary,
                        fontSize = ComponentTokens.fontSize14,
                        fontFamily = TypographyTokens.resolveFamily(TypographyTokens.BODY),
                        lineHeight = 22.sp,
                    ),
                )
            }
        }
    }
}
