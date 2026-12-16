package io.legado.app.ui.onboarding

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.legado.app.help.config.AppConfig
import io.legado.app.help.onboarding.OnboardingGuide
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.contract.ComponentSystemParams
import io.legado.app.ui.main.MainActivity
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.skin.compose.SkinProvider
import io.legado.app.ui2.skin.model.SkinId
import io.legado.app.ui2.skin.model.SkinPalette
import io.legado.app.ui2.skin.spec.SkinRegistry
import io.legado.app.ui2.typo.typeface.TypographyTokens

/**
 * 落文 · 首启三步速览宿主（ui/onboarding 独占）。
 *
 * 〔入口〕由 [MainActivity] 首启入口按 [AppConfig.onboardingSeen] 判定跳转：未看过先落本页，
 * 看完 / 跳过回写偏好后进主壳；启动动画 [io.legado.app.ui.welcome.WelcomeActivity] 的收口链路
 * 不在本页之前拦截，既有直达书架路径不受影响。
 *
 * 〔内容〕三步清单唯一真值在 [OnboardingGuide]（书架 → 阅读 → 地图）；本页只装配横滑 / 下一步 /
 * 跳过 / 完成动作与皮肤色板，不另存第二套文案。
 *
 * 〔兜底〕步骤序号越界由 [OnboardingGuide.stepAt] 回落首步；偏好读写失败在 AppConfig 侧吞掉，
 * 不崩、不循环弹窗；返回键等同跳过，直接收口进主界面。
 */
class OnboardingActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val skin = SkinRegistry.byId(SkinId(AppConfig.uiSkinId))
            SkinProvider(skin = skin) {
                OnboardingGuideScreen(onComplete = ::complete)
            }
        }
    }

    /** 收口：回写已读标记（失败静默）后进主界面，再结束本页。 */
    private fun complete() {
        runCatching { AppConfig.onboardingSeen = true }
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        complete()
    }
}

/**
 * 三步速览画面。
 *
 * @param onComplete 跳过 / 走完 / 返回时的收口回调，由宿主落偏好并跳转主界面
 */
@Composable
fun OnboardingGuideScreen(
    onComplete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val steps = OnboardingGuide.steps
    var currentIndex by remember { mutableIntStateOf(0) }
    val safeIndex = currentIndex.coerceIn(0, steps.lastIndex)
    val step = OnboardingGuide.stepAt(safeIndex)
    val palette = LocalSkin.current.palette

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(palette.paperBase))
            .detectSwipe(
                onSwipeNext = { if (safeIndex < steps.lastIndex) currentIndex = safeIndex + 1 },
                onSwipePrevious = { if (safeIndex > 0) currentIndex = safeIndex - 1 },
            ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    horizontal = ComponentTokens.spaceXl,
                    vertical = ComponentTokens.spaceXl,
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                GhostActionButton(
                    label = SKIP_LABEL,
                    contentDescription = "跳过引导",
                    onClick = onComplete,
                )
            }

            Spacer(Modifier.weight(1f))

            BasicText(
                text = step.title,
                style = TypographyTokens.toTextStyle(
                    TypographyTokens.TITLE,
                    Color(palette.textPrimary),
                ),
                modifier = Modifier.semantics { contentDescription = step.title },
            )

            Spacer(Modifier.height(ComponentTokens.spaceLg))

            // 竖排说明文案：逐字竖列，空白仅断句不参与竖排。
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs),
                modifier = Modifier.semantics { contentDescription = step.description },
            ) {
                step.description.filter { !it.isWhitespace() }.forEach { char ->
                    BasicText(
                        text = char.toString(),
                        style = TypographyTokens.toTextStyle(
                            TypographyTokens.BODY,
                            Color(palette.textSecondary),
                        ),
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            StepIndicator(
                total = steps.size,
                current = safeIndex,
                palette = palette,
            )

            Spacer(Modifier.height(ComponentTokens.spaceMd))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (safeIndex > 0) {
                    GhostActionButton(
                        label = BACK_LABEL,
                        contentDescription = "上一步",
                        onClick = { currentIndex = safeIndex - 1 },
                    )
                } else {
                    Spacer(Modifier.fillMaxWidth(0.24f))
                }
                if (safeIndex < steps.lastIndex) {
                    PrimaryActionButton(
                        label = NEXT_LABEL,
                        contentDescription = "下一步",
                        onClick = { currentIndex = safeIndex + 1 },
                    )
                } else {
                    PrimaryActionButton(
                        label = FINISH_LABEL,
                        contentDescription = "完成引导",
                        onClick = onComplete,
                    )
                }
            }
        }
    }
}

/** 三步圆点指示：当前步暖金实心，其余细线描边。 */
@Composable
private fun StepIndicator(
    total: Int,
    current: Int,
    palette: SkinPalette,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm)) {
        repeat(total) { index ->
            val isCurrent = index == current
            Box(
                modifier = Modifier
                    .size(ComponentTokens.spaceXs)
                    .clip(RoundedCornerShape(ComponentTokens.pillRadius))
                    .background(
                        if (isCurrent) Color(palette.gold1) else Color(palette.strokeHairline),
                    ),
            )
        }
    }
}

/** 次要动作：纸底描边，墨色文字。 */
@Composable
private fun GhostActionButton(
    label: String,
    contentDescription: String,
    onClick: () -> Unit,
) {
    val palette = LocalSkin.current.palette
    Box(
        modifier = Modifier
            .heightIn(min = ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp)
            .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
            .background(Color(palette.paperRaised))
            // 显式 this 指 receiver 属性：外层参数同名会遮蔽 receiver，裸赋值会被判 val 不可改。
            .semantics { this.contentDescription = contentDescription }
            .clickable(onClick = onClick)
            .padding(
                horizontal = ComponentTokens.spaceMd,
                vertical = ComponentTokens.spaceSm,
            ),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = TypographyTokens.toTextStyle(
                TypographyTokens.BODY,
                Color(palette.textSecondary),
            ),
        )
    }
}

/** 主要动作：暖金底，墨色文字。 */
@Composable
private fun PrimaryActionButton(
    label: String,
    contentDescription: String,
    onClick: () -> Unit,
) {
    val palette = LocalSkin.current.palette
    Box(
        modifier = Modifier
            .heightIn(min = ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp)
            .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
            .background(Color(palette.gold1))
            .semantics { this.contentDescription = contentDescription }
            .clickable(onClick = onClick)
            .padding(
                horizontal = ComponentTokens.spaceLg,
                vertical = ComponentTokens.spaceSm,
            ),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = label,
            style = TypographyTokens.toTextStyle(
                TypographyTokens.BODY,
                Color(palette.textPrimary),
            ),
        )
    }
}

/** 横滑手势修饰：累计横向位移，过阈值后按方向翻页；边界处不越界。 */
@Composable
private fun Modifier.detectSwipe(
    onSwipeNext: () -> Unit,
    onSwipePrevious: () -> Unit,
): Modifier {
    var dragTotal by remember { mutableIntStateOf(0) }
    return this.pointerInput(Unit) {
        detectHorizontalDragGestures(
            onDragStart = { dragTotal = 0 },
            onDragEnd = {
                when {
                    dragTotal < -SWIPE_THRESHOLD_PX -> onSwipeNext()
                    dragTotal > SWIPE_THRESHOLD_PX -> onSwipePrevious()
                }
                dragTotal = 0
            },
        ) { _, dragAmount ->
            // detectHorizontalDragGestures 的 dragAmount 是横向位移 Float(px)，不是 Offset；
            // 不可取 .x。累加进 Int 累计值，与阈值 Int 比较口径一致。
            dragTotal += dragAmount.toInt()
        }
    }
}

private const val SWIPE_THRESHOLD_PX = 48

private const val SKIP_LABEL = "跳过"
private const val BACK_LABEL = "上一步"
private const val NEXT_LABEL = "下一步"
private const val FINISH_LABEL = "完成"
