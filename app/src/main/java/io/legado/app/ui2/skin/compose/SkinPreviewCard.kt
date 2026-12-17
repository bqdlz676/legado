package io.legado.app.ui2.skin.compose

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.contract.ComponentSystemParams
import io.legado.app.ui2.skin.modifier.inkGlow
import io.legado.app.ui2.skin.modifier.silkTexture
import io.legado.app.ui2.skin.spec.SkinSpec

/**
 * 皮肤预览卡：一套内置皮肤一张，卡内元素只取该皮肤自身 [SkinSpec.palette]，不混当前皮肤配色，
 * 保证三套并排可横比纸面 / 墨色 / 描边 / 暖金。
 *
 * 四组色槽（全来自 `spec.palette`，无裸 hex、不读 LocalSkin）：纸面底 `paperBase`，内嵌书页
 * `paperRaised`；墨色书名 `textPrimary`、正文 `textSecondary` / `textTertiary`；暖金描边选中
 * `gold1` 加粗 2dp、未选中 `strokeHairline` 细线；暖金点题 `accent` 小条 + `gold1` 金点。
 * 选中弹簧复用该皮肤 motion 的 stiffness / damping，与 [SkinSwitcher] 同一套 spring 构造。
 */
@Composable
fun SkinPreviewCard(
    spec: SkinSpec,
    selected: Boolean,
    onPick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = spec.palette
    val shape = RoundedCornerShape(ComponentTokens.cardRadius)

    val scale by animateFloatAsState(
        targetValue = if (selected) 1.04f else 1f,
        animationSpec = spring(
            stiffness = spec.motion.springStiffness,
            dampingRatio = spec.motion.springDamping,
        ),
        label = "skin-card-scale",
    )

    val borderColor = if (selected) Color(palette.gold1) else Color(palette.strokeHairline)
    val borderWidth = if (selected) 2.dp else 1.dp

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(Color(palette.paperBase), shape)
            .silkTexture(spec = spec)
            .inkGlow(spec = spec, intensity = if (selected) 1f else 0.35f)
            .border(borderWidth, borderColor, shape)
            .heightIn(min = ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp)
            .semantics { contentDescription = spec.name }
            .clickable(onClick = onPick),
    ) {
        Column(
            modifier = Modifier.padding(ComponentTokens.spaceMd),
            verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm),
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(palette.paperRaised))
                    .padding(ComponentTokens.spaceSm),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(width = 3.dp, height = 14.dp)
                                .background(Color(palette.accent), RoundedCornerShape(2.dp)),
                        )
                        Spacer(Modifier.width(6.dp))
                        BasicText(
                            text = spec.name,
                            style = TextStyle(
                                color = Color(palette.textPrimary),
                                fontSize = 15.sp,
                                fontFamily = InkFonts.composeTitleFamily,
                                fontWeight = FontWeight(ComponentSystemParams.WEIGHT_TITLE),
                            ),
                        )
                    }
                    BasicText(
                        text = "纸上春秋，墨色浮沉之间；",
                        style = TextStyle(
                            color = Color(palette.textSecondary),
                            fontSize = 12.sp,
                            fontFamily = InkFonts.composeFamily,
                            fontWeight = FontWeight(ComponentSystemParams.WEIGHT_BODY),
                        ),
                    )
                    BasicText(
                        text = "金墨一线，点染书眉行间。",
                        style = TextStyle(
                            color = Color(palette.textTertiary),
                            fontSize = 12.sp,
                            fontFamily = InkFonts.composeFamily,
                            fontWeight = FontWeight(ComponentSystemParams.WEIGHT_BODY),
                        ),
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .size(6.dp)
                        .background(Color(palette.gold1), RoundedCornerShape(50)),
                )
                Spacer(Modifier.width(ComponentTokens.spaceXs))
                BasicText(
                    text = if (spec.isDark) "暗" else "亮",
                    style = TextStyle(
                        color = Color(palette.textTertiary),
                        fontSize = 11.sp,
                        fontFamily = InkFonts.composeFamily,
                    ),
                )
                Spacer(Modifier.weight(1f))
            }
        }
    }
}
