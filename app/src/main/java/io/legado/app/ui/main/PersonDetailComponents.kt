package io.legado.app.ui.main

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import io.legado.app.R
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.motion.InkMotion
import io.legado.app.ui.components.rememberSpringEnter
import io.legado.app.ui.components.springEnter
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 人物详情 Compose 展示层：与 [PersonDetailActivity] 装配层同包，档案模型 / 邻居视图类型
 * 直接引用 Activity 文件内定义；本文件只放版式与交互，不持有数据装配逻辑。
 */

@Composable
internal fun PersonDetailScreen(
    model: PersonDetailModel?,
    anchorLabel: String?,
    neighborView: ArtifactNeighborView?,
    pathViews: List<ArtifactPathView>,
    onBack: () -> Unit,
    onNeighborClick: (String) -> Unit,
) {
    // 动效降级档：系统减少动画时按压弹簧 / 进场弹簧退化为近瞬时档，不抖动、不过冲。
    val reduced = LocalSkin.current.motion.reduced
    // 页面入场 spring：复用仓内既有 rememberSpringEnter 先例（R79 发现页 / 搜索页同口径）。
    val enter = rememberSpringEnter(visible = true)

    Column(
        Modifier
            .fillMaxSize()
            .background(ComponentTokens.bgPage)
            .springEnter(enter)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = ComponentTokens.spaceXl)
            .padding(top = ComponentTokens.spaceMd, bottom = ComponentTokens.space2Xl),
    ) {
        PersonTopBar(onBack = onBack, reduced = reduced)

        val m = model ?: return
        val header = m.header

        // 档案头卡：本名 / 生卒注音 / 朝代身份 / 称谓别名；绢帛面 + 发丝描边，与条目卡同容器规格。
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(ComponentTokens.cardRadius))
                .background(ComponentTokens.bgSurface)
                .border(
                    ComponentTokens.borderWidth,
                    ComponentTokens.colorDivider,
                    RoundedCornerShape(ComponentTokens.cardRadius),
                )
                .padding(ComponentTokens.spaceMd),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm)) {
                BasicText(
                    text = header.name,
                    style = TextStyle(
                        fontFamily = InkFonts.composeTitleFamily,
                        color = ComponentTokens.textPrimary,
                        fontSize = ComponentTokens.fontSize34,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.06.sp,
                    ),
                    modifier = Modifier.padding(top = ComponentTokens.spaceXs),
                )
                if (header.lifeVisible) {
                    BasicText(
                        text = header.life,
                        style = TextStyle(
                            fontFamily = InkFonts.composeFamily,
                            color = ComponentTokens.textSecondary,
                            fontSize = ComponentTokens.fontSize16,
                        ),
                        modifier = Modifier.padding(top = ComponentTokens.spaceSm),
                    )
                }
                if (header.metaVisible) {
                    BasicText(
                        text = header.meta,
                        style = TextStyle(
                            fontFamily = InkFonts.composeFamily,
                            color = ComponentTokens.textTertiary,
                            fontSize = ComponentTokens.fontSize13_5,
                        ),
                        modifier = Modifier.padding(top = ComponentTokens.spaceSm),
                    )
                }
                if (header.aliasVisible) {
                    BasicText(
                        text = header.alias,
                        style = TextStyle(
                            fontFamily = InkFonts.composeFamily,
                            color = ComponentTokens.textTertiary,
                            fontSize = ComponentTokens.fontSize13,
                        ),
                        modifier = Modifier.padding(top = ComponentTokens.spaceSm),
                    )
                }
            }
        }

        Spacer(Modifier.height(ComponentTokens.spaceMd))

        // 档案条目卡：分块条目 / 节奏条 / 邻居脉络 / 出场段落归入同一绢帛面。
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(ComponentTokens.cardRadius))
                .background(ComponentTokens.bgSurface)
                .border(
                    ComponentTokens.borderWidth,
                    ComponentTokens.colorDivider,
                    RoundedCornerShape(ComponentTokens.cardRadius),
                )
                .padding(ComponentTokens.spaceMd),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm)) {
                m.blocks.forEach { block ->
                    when (block) {
                        is DetailBlock.EraRow -> InfoRow(block.text)
                        is DetailBlock.Title -> SectionTitle(block.text)
                        is DetailBlock.Info -> InfoRow(
                            text = block.line.label?.let { "$it　${block.line.body}" } ?: block.line.body,
                            singleLine = block.line.singleLine,
                        )
                        is DetailBlock.Summary -> ClickableRow(
                            text = block.line.text,
                            contentDesc = block.line.contentDesc,
                            action = block.line.action,
                        )
                        is DetailBlock.Recent -> RecentRow(block.line)
                        is DetailBlock.RhythmHint -> InfoRow(block.text)
                        is DetailBlock.RhythmBar -> RhythmBarRow(block)
                        is DetailBlock.CoRow -> ClickableRow(
                            text = "${block.display} · 共现 ${block.chapters} 章",
                            action = block.action,
                        )
                        is DetailBlock.DupRow -> ClickableRow(text = block.text, action = block.action)
                        is DetailBlock.GraphBox -> ArtifactGraphPanel(
                            anchorLabel = anchorLabel,
                            neighborView = neighborView,
                            pathViews = pathViews,
                            onNeighborClick = onNeighborClick,
                        )
                    }
                }

                SectionTitle("出场段落")
                m.appearances.forEach { appearance ->
                    InfoRow(appearance)
                }
            }
        }
    }
}

/** 顶栏：返回气泡（按压微缩放回弹）+ 三级字 caption；描边 / 圆角取组件 token，不挂 Material ripple。 */
@Composable
private fun PersonTopBar(onBack: () -> Unit, reduced: Boolean) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.95f else 1f,
        animationSpec = InkMotion.pressSpring(reduced),
        label = "person-back-press",
    )
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = ComponentTokens.spaceMd),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(36.dp)
                .graphicsLayer(scaleX = scale, scaleY = scale)
                .clip(RoundedCornerShape(ComponentTokens.bubbleRadius))
                .border(
                    ComponentTokens.borderWidth,
                    ComponentTokens.colorDivider,
                    RoundedCornerShape(ComponentTokens.bubbleRadius),
                )
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = onBack,
                )
                .semantics { contentDescription = "返回" },
            contentAlignment = Alignment.Center,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_arrow_back),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(ComponentTokens.spaceLg))
        BasicText(
            text = "人物详情",
            style = TextStyle(
                fontFamily = InkFonts.composeFamily,
                color = ComponentTokens.textTertiary,
                fontSize = ComponentTokens.fontSize13,
            ),
            modifier = Modifier.weight(1f),
        )
    }
}

/** 区块小标题：15sp、bold、主字墨色，上留白 16dp（对齐旧 XML「出场段落」标题）。 */
@Composable
private fun SectionTitle(text: String) {
    BasicText(
        text = text,
        style = TextStyle(
            fontFamily = InkFonts.composeTitleFamily,
            color = ComponentTokens.textPrimary,
            fontSize = ComponentTokens.fontSize15,
            fontWeight = FontWeight.Bold,
        ),
        modifier = Modifier.padding(top = ComponentTokens.spaceXl),
    )
}

/** 档案信息行：14.5sp 主字墨色，单行省略；纵向内边距 10dp。 */
@Composable
private fun InfoRow(text: String, singleLine: Boolean = false) {
    BasicText(
        text = text,
        style = TextStyle(
            fontFamily = InkFonts.composeFamily,
            color = ComponentTokens.textPrimary,
            fontSize = ComponentTokens.fontSize14_5,
            lineHeight = 16.sp,
        ),
        maxLines = if (singleLine) 1 else Int.MAX_VALUE,
        modifier = Modifier.padding(vertical = ComponentTokens.space10),
    )
}

/** 可点击档案行：整行可点跳转；按压微缩放回弹，contentDesc 挂 TalkBack 语义。 */
@Composable
private fun ClickableRow(
    text: String,
    contentDesc: String? = null,
    action: (() -> Unit)?,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = InkMotion.pressSpring(),
        label = "person-row-press",
    )
    val mod = Modifier
        .semantics { contentDesc?.let { contentDescription = it } }
        .graphicsLayer(scaleX = scale, scaleY = scale)
        .then(
            if (action != null) {
                Modifier.clickable(
                    interactionSource = interaction,
                    indication = null,
                    onClick = action,
                )
            } else {
                Modifier
            },
        )
    BasicText(
        text = text,
        style = TextStyle(
            fontFamily = InkFonts.composeFamily,
            color = ComponentTokens.textPrimary,
            fontSize = ComponentTokens.fontSize14_5,
            lineHeight = 16.sp,
        ),
        modifier = mod.padding(vertical = ComponentTokens.space10),
    )
}

/** 最近出场行：B 口径行首书名前缀，后台回填后替换《兜底串》。 */
@Composable
private fun RecentRow(line: DetailRecentLine) {
    val prefix = if (line.useBookScope) "" else "《${line.label ?: line.fallbackLabel}》"
    val summary = line.summary
    val text = when {
        prefix.isEmpty() && summary != null -> "${line.chapterLabel} · $summary"
        prefix.isEmpty() -> line.chapterLabel
        summary != null -> "$prefix${line.chapterLabel} · $summary"
        else -> "$prefix${line.chapterLabel}"
    }
    ClickableRow(text = text, contentDesc = line.contentDesc, action = line.action)
}

/** 出场节奏密度条：互操作既有自绘 View，分桶数据 / 可点标记 / 读屏语义原样透传。 */
@Composable
private fun RhythmBarRow(block: DetailBlock.RhythmBar) {
    AndroidView(
        factory = { AppearanceRhythmBar(it) },
        modifier = Modifier
            .fillMaxWidth()
            .height(36.dp),
        update = { bar ->
            bar.setData(block.buckets, block.total, block.clickable)
            bar.contentDescription = block.desc
            bar.setOnBucketClickListener { index -> block.onBucket(index) }
        },
    )
}

/**
 * X11 名物脉络盒：锚点 / 两跳邻居分桶 / 逐级路径；邻居名可点换锚，链路可连续走。
 * 邻居 / 路径查询异常由投影件收口为兜底理由行，不外抛炸档案区。
 */
@Composable
private fun ArtifactGraphPanel(
    anchorLabel: String?,
    neighborView: ArtifactNeighborView?,
    pathViews: List<ArtifactPathView>,
    onNeighborClick: (String) -> Unit,
) {
    val view = neighborView ?: return
    val era = anchorLabel?.takeIf { it.isNotBlank() } ?: "年代未载"
    InfoRow("所处年代　$era")
    InfoRow("锚点　${view.anchor}")

    val reason = view.fallbackReason
    if (reason != null) {
        InfoRow("脉络　$reason")
        return
    }

    view.buckets.forEach { bucket ->
        InfoRow("${bucket.relationWire}（${bucket.neighbors.size} 条邻居）")
        bucket.neighbors.forEach { neighbor ->
            NeighborLine(name = neighbor.name, hops = neighbor.hops, onNeighborClick = onNeighborClick)
        }
    }

    if (pathViews.isEmpty()) {
        InfoRow("暂无可达牵连路径")
        return
    }
    pathViews.forEach { path ->
        InfoRow("链 ${path.length} 跳　${path.sentence}")
        path.candidates.forEach { candidate ->
            InfoRow("另途　${candidate.sentence}（${candidate.length}跳）")
        }
    }
}

/** 邻居条目：点邻居名换锚；按压微缩放回弹，邻居名 / 跳数原样透传。 */
@Composable
private fun NeighborLine(name: String, hops: Int, onNeighborClick: (String) -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = InkMotion.pressSpring(),
        label = "person-neighbor-press",
    )
    BasicText(
        text = "· $name（${hops}跳）",
        style = TextStyle(
            fontFamily = InkFonts.composeFamily,
            color = ComponentTokens.textPrimary,
            fontSize = ComponentTokens.fontSize14_5,
            lineHeight = 16.sp,
        ),
        modifier = Modifier
            .graphicsLayer(scaleX = scale, scaleY = scale)
            .clickable(interactionSource = interaction, indication = null) { onNeighborClick(name) }
            .padding(vertical = 4.dp),
    )
}
