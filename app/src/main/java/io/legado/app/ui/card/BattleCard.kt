package io.legado.app.ui.card

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import io.legado.app.ui.book.read.ink.InkFonts

/**
 * 落文 · 发现页「战役精选横卡」（切片-25「二、发现页 · 战役精选横卡」逐字落地）。
 *
 * 本文件只做第 2 类横卡：五态 / 阴影 / 圆角 / 颗粒 / 骨架光带全部复用 [CardBase] 与
 * [CardTokens]，不在此另造色值、圆角或动效；卡片自身只负责横排排版、暖金边框、毛玻璃底
 * 与横向 scroll-snap 吸附。
 */

/**
 * 战役横卡数据模型。
 *
 * @param title 战役名，标题横排 16sp 墨色 Bold；适用：卡内最高一级文字。
 * @param subtitle 时期 / 对阵，副标题 12sp 石青；适用：标题下的次级标注行。
 * @param description 一句题注，11sp 云灰；适用：一句话描述，超长单行截断。
 * @param watchedStage 已看阶段数；适用：进度条已读段与「n/总 阶段已看」文案。
 * @param totalStage 总阶段数（如 10）；适用：进度分母，≤0 时卡片按 0 进度兜底，不除零。
 */
data class BattleCardData(
    val title: String,
    val subtitle: String,
    val description: String,
    val watchedStage: Int,
    val totalStage: Int,
)

/**
 * 战役精选横滑列：LazyRow + [rememberSnapFlingBehavior] 实现 scroll-snap 吸附居中。
 *
 * 为什么用官方 snap fling：项目 BOM 2026.06.01 已提供该 API（发现页 bento 栅格同款用法），
 * 松手后把最近一张卡片吸到可视区居中；无需自写 animateScrollToItem 回中。
 *
 * @param battles 战役卡片数据；空列表由调用方给空态兜底，本子组件不渲染空白槽。
 * @param state 基座五态；Loading 态下 [CardBase] 自绘同尺寸骨架灰块 + 暖金斜光带 1.5s 扫过。
 * @param onBattleClick 卡片点击回调；按压态（CardState.Pressed）由交互状态机在外层驱动。
 *
 * 〔宿主现状，2026-12-10 复核〕零外部调用方：发现页目前用的是自建 `InkExploreCards` 战役卡。
 * 本函数是「发现页整列换成 D29 战役卡」的落地点——换法只需把那边战役卡的 composable 整段换成
 * `BattleCardRow(battles = ..., state = CardStateMapper.toCardState(state.interaction))`，
 * 同屏差异（圆角 16dp 统一 / 阴影落 12dp / 槽距 12dp）写在 `docs/wins/09-一致性与观感.md` 第十一节。
 * 保留而不删的理由：它是接缝封装（吸附横滑 + 五态透传）本身，删了等于把迁移成本退回给宿主。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BattleCardRow(
    battles: List<BattleCardData>,
    modifier: Modifier = Modifier,
    state: CardState = CardState.Default,
    onBattleClick: (BattleCardData) -> Unit = {},
) {
    val listState = rememberLazyListState()
    // 吸附甩动行为：与 LazyRow 状态同源，吸附目标即当前列表项；适用：横向一卡一吸。
    val snapFling = rememberSnapFlingBehavior(lazyListState = listState)

    LazyRow(
        state = listState,
        flingBehavior = snapFling,
        modifier = modifier,
        // 卡片间距取基座 token 12dp，不另造间距；两侧留同值边距让首尾卡也能吸附到居中位。
        contentPadding = PaddingValues(horizontal = CardTokens.cardGap),
        horizontalArrangement = Arrangement.spacedBy(CardTokens.cardGap),
    ) {
        // key 用下标而不是 title：LazyRow 的 key 必须在一屏内唯一，两场同名战役（不同年份的同名战斗，
        // 或占位数据重复）会让 Compose 抛 "key ... was already used"。下标在本列是稳定的——
        // 列表整体刷新时下标含义不变（同一次组合内 count 与顺序确定），不会造成错位重组。
        items(count = battles.size, key = { index -> index }) { index ->
            val battle = battles[index]
            BattleCard(
                data = battle,
                state = state,
                onClick = { onBattleClick(battle) },
            )
        }
    }
}

/**
 * 单张战役精选横卡。
 *
 * 尺寸：宽 = 屏宽 × 0.85，高 96dp（切片-25 原文尺寸）；圆角 / 阴影 / 颗粒走基座，
 * 本组件只在内容层追加规格指定的暖金 1px 边框与毛玻璃底。
 */
@Composable
fun BattleCard(
    data: BattleCardData,
    modifier: Modifier = Modifier,
    state: CardState = CardState.Default,
    onClick: () -> Unit = {},
) {
    // 屏宽取当前配置宽度；0.85f 为规格占比，横卡一屏露出约一张半，留出吸附与相邻卡提示。
    val screenWidthDp = LocalConfiguration.current.screenWidthDp
    // 卡片外形圆角复用基座 16dp；shape 同时供底色 / 边框 / 裁剪复用，避免各造一个 Shape。
    val shape: Shape = RoundedCornerShape(CardTokens.cardRadius)

    CardBase(
        state = state,
        modifier = modifier
            // 读屏语义：横卡四行信息（标题 / 副标题 / 描述 / 进度）此前读屏只念成四段孤立文本，
            // 补状态播报让「骨架中 / 不可用」可听（八关之无障碍）。
            .semantics {
                stateDescription = when (state) {
                    CardState.Disabled -> "不可用"
                    CardState.Loading -> "加载中"
                    // 与视觉层的兜底对齐：标题为空时视觉上写「未命名战役」，语义上也要念同一句，
                    // 否则读屏用户听到的是一段空白，而明眼人看到的是一张有字的卡——两套事实。
                    else -> data.title.ifBlank { "未命名战役" }
                }
            }
            // 宽=屏宽×0.85：规格横卡宽度；适用：发现页战役精选横滑项。
            .width((screenWidthDp * 0.85f).dp)
            // 高 96dp 规格下限：改用 heightIn(min=)，行距抬到 8dp 后常态仍是 96dp 观感，
            // 系统字号放大时卡片跟着长高而不是把第四行裁掉（极端字号边界）。
            .heightIn(min = 96.dp)
            .clickable(
                // role = Button：整卡可点必须声明角色，否则 TalkBack 只说「双击以激活」不说「按钮」。
                role = Role.Button,
                onClick = onClick,
            ),
    ) {
        Box(Modifier.fillMaxSize()) {
            // 毛玻璃底层：纸白 80% 半透明 + 8dp 模糊；低版本降级为纯半透明纸白（见下方注释）。
            Box(
                Modifier
                    .fillMaxSize()
                    .battleGlassBackdrop(shape)
            )
            // 边框独立叠在模糊层之上：避免模糊把暖金 1px 边线柔化虚掉。
            Box(
                Modifier
                    .fillMaxSize()
                    // 暖金 #D4A54A 1px 边框：规格原文指定战役横卡为少数带边框变体；色值取 token 暖金。
                    .border(1.dp, CardTokens.warmGold, shape)
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    // 内边距 14dp 横向 / 12dp 纵向：96dp 高内排四行不贴边；规格未给，基座兜底值。
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                // 四行信息 8dp 槽距：间距下限 8dp（原 6dp 低于下限）；高度已改 heightIn(min=96dp) 消化增量。
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // 标题行：战役专题图标（切片-24 TOPIC_BATTLE：交叉双剑 + 描边五星）前置，墨色同标题；
                // 图标 contentDescription 置 null，标题文字承担读屏语义，不重复播报。
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Image(
                        painter = painterResource(TopicIcons.iconFor(TopicSlot.BATTLE)),
                        colorFilter = ColorFilter.tint(CardTokens.ink),
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    BasicText(
                        // 标题空时兜底「未命名战役」：空白标题栏只剩一个右箭头，读者会以为卡出错了。
                        text = data.title.ifBlank { "未命名战役" },
                        // 标题单行省略：横卡标题栏要与箭头同一视觉行，换行会把箭头挤到第二行。
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(
                            fontFamily = InkFonts.composeTitleFamily,
                            fontWeight = FontWeight.Bold,
                            // 16sp：规格战役横卡标题字号；适用：卡内一级标题，与 CardTokens.text16 同值。
                            fontSize = CardTokens.text16,
                            color = CardTokens.ink,
                        ),
                        modifier = Modifier.weight(1f),
                    )
                    // 标题与箭头 8dp：间距下限 8dp（原 6dp 低于下限），箭头不与末字粘连。
                    Spacer(Modifier.width(8.dp))
                    BasicText(
                        text = "→",
                        style = TextStyle(
                            fontWeight = FontWeight.Bold,
                            fontSize = CardTokens.text16,
                            color = CardTokens.ink,
                        ),
                    )
                }

                // 云灰细线 1px（线宽，非间距）：标题与下方信息分隔；色取云灰，细线不抢标题层级。
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(CardTokens.cloudGray)
                )

                // 副标题 12sp 石青：时期 / 对阵等次级标注；适用：标题下第一行说明。
                // 为空则整行不画：Column 用 spacedBy(8dp)，少一个子项就少一段槽距，不会留半行空白。
                if (data.subtitle.isNotBlank()) {
                    BasicText(
                        text = data.subtitle,
                        // 副标题单行省略：时期 / 对阵串超长时不挤掉下方描述与进度行。
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(
                            fontFamily = InkFonts.composeFamily,
                            // 12sp：规格副标题字号；与 CardTokens.text12 同值。
                            fontSize = CardTokens.text12,
                            color = CardTokens.stoneBlue,
                        ),
                    )
                }

                // 一句话描述 11sp 云灰；适用：题注长句，单行截断不撑破 96dp 卡高。
                if (data.description.isNotBlank()) {
                    BasicText(
                        text = data.description,
                        maxLines = 1,
                        // 省略号收尾：硬裁会切出半个字，看不清是截断还是文案本身缺字。
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(
                            fontFamily = InkFonts.composeFamily,
                            // 11sp：规格一句话描述字号；与 CardTokens.text11 同值。
                            fontSize = CardTokens.text11,
                            color = CardTokens.cloudGray,
                        ),
                    )
                }

                // 进度行：朱砂已读段 + 云灰未读轨 + 「n/总 阶段已看」文案。
                val progress = if (data.totalStage <= 0) {
                    // 总阶段缺失按 0 进度兜底：不除零、不留空条；适用：年份 / 进度缺数据的边界情况。
                    0f
                } else {
                    (data.watchedStage.toFloat() / data.totalStage).coerceIn(0f, 1f)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .weight(1f)
                            // 轨道高 3dp（进度线线宽，非间距，按线宽豁免）：规格未给进度条粗细，取基座兜底细线；适用：横卡底部进度轨。
                            .height(3.dp)
                            .background(CardTokens.cloudGray, shape)
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth(progress)
                                // 进度线线宽 3dp（非间距）：与轨道同粗，已读段贴轨不露缝。
                                .height(3.dp)
                                // 已读段取朱砂：token 语义即「已读进度」；适用：进度条完成部分。
                                .background(CardTokens.cinnabar, shape)
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    BasicText(
                        text = "${data.watchedStage}/${data.totalStage} 阶段已看",
                        // 阶段计数单行：大数值（如 1234/5678）也不许换行挤掉进度条。
                        maxLines = 1,
                        style = TextStyle(
                            // 10sp：进度说明文字低于描述行；规格未给字号，取 token text10 辅助标注档。
                            fontSize = CardTokens.text10,
                            color = CardTokens.cloudGray,
                        ),
                    )
                }
            }
        }
    }
}

/**
 * 战役横卡毛玻璃底层：纸白 80% + backdrop-blur 8dp。
 *
 * 模糊实现：API 31（S）及以上走 [Modifier.blur] RenderEffect 高斯模糊，半径 8.dp 对应规格 8px；
 * API 31 以下无 RenderEffect，降级为半透明纸白底，不伪造模糊采样（与 InkHalfSheet 同一口径）。
 * 注意：Compose 的 blur 模糊的是图层自身内容，真正的窗口级 backdrop 采样由窗口层统一 mediate，
 * 此处半透明纸白 0.8f 先承担「透出底层」的视觉职责。
 */
private fun Modifier.battleGlassBackdrop(shape: Shape): Modifier {
    // 只铺纸白 80%：规格「纸白 80% backdrop-blur 8px」，但这一层是没有子内容、只画底色的 Box，
    // Compose 的 blur 模糊的是「图层自身内容」，对一片纯色做 8dp 高斯只能把边缘软掉，看不到任何背后景物，
    // 代价却是每卡一个 RenderEffect 离屏图层（低端机每帧多一次合成）。真磨砂由「80% 透出底层 + 基座颗粒」承担，
    // 与 `InkFrost.kt` 同一口径：有内容的层才值得模糊。API 判断随之不再需要，低版本也不再有分支。
    return background(CardTokens.cardPaper.copy(alpha = 0.8f), shape)
}
