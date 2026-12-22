package io.legado.app.ui.about

// B-2：关于页补返回入口与「反馈 / 检查更新 / 隐私 / 许可 / 免责」入口行，复用既有弹窗与 MD 渲染通道；
// 品牌视觉（竖排落文 + 朱砂短竖 + 底部字幕）保留。行件不自造第二套视觉，文案走 strings 资源。

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.BuildConfig
import io.legado.app.R
import io.legado.app.constant.AppConst
import io.legado.app.constant.AppLog
import io.legado.app.help.UpdateChecker
import io.legado.app.help.UpdateManifest
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.widget.dialog.TextDialog
import io.legado.app.utils.toastOnUi
import kotlinx.coroutines.launch

/**
 * 落文 · 品牌关于页（类名保留供我的页 startActivity）。
 *
 * 结构：顶栏返回 → 竖排品牌字 + 版本号（含构建号小字）→ 合规 / 反馈入口行 → 底部字幕。
 * 反馈走既有 [FeedbackDialog]；检查更新走既有 [UpdateCheckDialog] 链路；合规文档走既有
 * [TextDialog] MD 通道，与旧关于页同一渲染路径。
 */
class AboutInkActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 合规 / 反馈弹窗需要 Activity 的 FragmentManager，显式把宿主传进内容层。
        setContent { AboutInkBrand(activity = this, onBack = { finish() }) }
    }
}

@Composable
private fun AboutInkBrand(activity: AppCompatActivity, onBack: () -> Unit) {
    val density = LocalDensity.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // 检查更新在途态与新版本清单；命中新版本挂既有 UpdateCheckDialog。
    var checkingUpdate by remember { mutableStateOf(false) }
    var updateManifest by remember { mutableStateOf<UpdateManifest?>(null) }
    val brandName = stringResource(R.string.about_brand_name)
    val backDesc = stringResource(R.string.about_back)
    Column(
        Modifier
            .fillMaxSize()
            .background(ComponentTokens.bgPage)
            .padding(horizontal = ComponentTokens.spaceMd),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // 顶栏返回：左上角可见可点，回调到 [onBack]（旧版形参闲置，B-2 接线）。
        Row(Modifier.fillMaxWidth().heightIn(ComponentTokens.spaceXl * 2)) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(ComponentTokens.cardRadius))
                    .clickable(onClick = onBack)
                    .semantics {
                        contentDescription = backDesc
                        role = Role.Button
                    }
                    .padding(ComponentTokens.spaceSm),
                contentAlignment = Alignment.Center,
            ) {
                androidx.compose.foundation.Canvas(Modifier.width(18.dp).height(18.dp)) {
                    val stroke = 1.6.dp.toPx()
                    drawLine(
                        color = ComponentTokens.textPrimary,
                        start = androidx.compose.ui.geometry.Offset(size.width * 0.65f, size.height * 0.25f),
                        end = androidx.compose.ui.geometry.Offset(size.width * 0.3f, size.height * 0.5f),
                        strokeWidth = stroke,
                    )
                    drawLine(
                        color = ComponentTokens.textPrimary,
                        start = androidx.compose.ui.geometry.Offset(size.width * 0.3f, size.height * 0.5f),
                        end = androidx.compose.ui.geometry.Offset(size.width * 0.65f, size.height * 0.75f),
                        strokeWidth = stroke,
                    )
                }
            }
        }

        Spacer(Modifier.height(24.dp))

        // 竖排品牌字；整段品牌名进读屏标签，不逐字朗读
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.semantics { contentDescription = brandName },
        ) {
            brandName.toList().forEach { char ->
                androidx.compose.foundation.text.BasicText(
                    text = char.toString(),
                    style = TextStyle(
                        color = ComponentTokens.textPrimary,
                        fontSize = 56.sp,
                        fontFamily = InkFonts.composeTitleFamily,
                        textAlign = TextAlign.Center,
                    ),
                )
            }
        }

        Spacer(Modifier.height(20.dp))
        // 朱砂短竖
        Box(
            Modifier
                .width(3.dp)
                .height(40.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(ComponentTokens.brandCopper),
        )
        Spacer(Modifier.height(16.dp))

        // 版本号 + 构建号小字（B-2：补 versionCode / 构建号）。
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            androidx.compose.foundation.text.BasicText(
                text = "${stringResource(R.string.version)} ${BuildConfig.VERSION_NAME}",
                style = TextStyle(color = ComponentTokens.textSecondary, fontSize = 13.sp),
            )
            androidx.compose.foundation.text.BasicText(
                text = stringResource(R.string.about_version_code, BuildConfig.VERSION_CODE),
                style = TextStyle(color = ComponentTokens.textTertiary, fontSize = 11.sp),
            )
        }

        Spacer(Modifier.height(28.dp))

        // 入口行：反馈 / 检查更新 / 隐私 / 许可 / 免责。
        AboutEntryRow(
            title = stringResource(R.string.feedback_title),
            summary = stringResource(R.string.feedback_summary),
        ) {
            runCatching {
                FeedbackDialog().show(activity.supportFragmentManager, FeedbackDialog::class.java.simpleName)
            }.onFailure { e ->
                AppLog.put("问题反馈弹窗拉起失败", e)
                context.toastOnUi(R.string.tip_cannot_jump_setting_page)
            }
        }

        AboutEntryRow(
            title = stringResource(R.string.check_update),
            summary = stringResource(R.string.check_update_summary),
        ) {
            val url = AppConfig.updateCheckUrl.trim()
            when {
                checkingUpdate -> Unit
                url.isBlank() -> context.toastOnUi(R.string.update_source_not_configured)
                else -> {
                    checkingUpdate = true
                    scope.launch {
                        runCatching { UpdateChecker.fetch(url) }
                            .onSuccess { manifest ->
                                if (UpdateChecker.isNewer(manifest, AppConst.appInfo.versionCode)) {
                                    updateManifest = manifest
                                } else {
                                    context.toastOnUi(R.string.update_already_latest)
                                }
                            }
                            .onFailure { e ->
                                AppLog.put("手动检查更新失败", e)
                                context.toastOnUi(R.string.update_check_failed)
                            }
                        checkingUpdate = false
                    }
                }
            }
        }

        AboutEntryRow(
            title = stringResource(R.string.privacy_policy),
            summary = stringResource(R.string.privacy_policy_summary),
        ) {
            showAboutMdAsset(activity, "privacyPolicy.md", R.string.privacy_policy)
        }

        AboutEntryRow(
            title = stringResource(R.string.license),
            summary = stringResource(R.string.license_summary),
        ) {
            showAboutMdAsset(activity, "LICENSE.md", R.string.license)
        }

        AboutEntryRow(
            title = stringResource(R.string.disclaimer),
            summary = stringResource(R.string.disclaimer_summary),
        ) {
            showAboutMdAsset(activity, "disclaimer.md", R.string.disclaimer)
        }

        Spacer(Modifier.weight(1f))

        // 底部字幕 marquee
        MarqueeMotto(Modifier.fillMaxWidth().padding(bottom = 48.dp))
    }

    updateManifest?.let { manifest ->
        UpdateCheckDialog(
            manifest = manifest,
            onDismiss = { updateManifest = null },
        )
    }
}

/** 合规文档：读取 assets 内 MD 后走既有 TextDialog（MD 模式）；失败收口 toast 不崩。 */
private fun showAboutMdAsset(activity: AppCompatActivity, assetName: String, titleRes: Int) {
    runCatching {
        val md = String(activity.assets.open(assetName).readBytes())
        val dialog = TextDialog(activity.getString(titleRes), md, TextDialog.Mode.MD)
        dialog.show(activity.supportFragmentManager, assetName)
    }.onFailure { e ->
        AppLog.put("合规文档打开失败: $assetName", e)
        activity.toastOnUi(R.string.tip_cannot_jump_setting_page)
    }
}

/** 关于页入口行：标题 + 副文案 + 箭头；读屏名称由标题与副文案承担。 */
@Composable
private fun AboutEntryRow(title: String, summary: String, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(ComponentTokens.cardRadius))
            .clickable(onClick = onClick)
            .semantics {
                contentDescription = if (summary.isBlank()) title else "$title · $summary"
                role = Role.Button
            }
            .padding(horizontal = ComponentTokens.spaceSm, vertical = ComponentTokens.spaceMd),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                androidx.compose.foundation.text.BasicText(
                    text = title,
                    style = TextStyle(
                        color = ComponentTokens.textPrimary,
                        fontSize = 15.sp,
                        fontFamily = InkFonts.composeFamily,
                    ),
                )
                if (summary.isNotBlank()) {
                    Spacer(Modifier.height(ComponentTokens.spaceXs))
                    androidx.compose.foundation.text.BasicText(
                        text = summary,
                        style = TextStyle(
                            color = ComponentTokens.textSecondary,
                            fontSize = 12.sp,
                            fontFamily = InkFonts.composeSansFamily,
                        ),
                    )
                }
            }
            Spacer(Modifier.width(ComponentTokens.spaceSm))
            androidx.compose.foundation.Canvas(Modifier.width(16.dp).height(16.dp)) {
                val stroke = 1.6.dp.toPx()
                drawLine(
                    color = ComponentTokens.textTertiary,
                    start = androidx.compose.ui.geometry.Offset(size.width * 0.35f, size.height * 0.3f),
                    end = androidx.compose.ui.geometry.Offset(size.width * 0.65f, size.height * 0.5f),
                    strokeWidth = stroke,
                )
                drawLine(
                    color = ComponentTokens.textTertiary,
                    start = androidx.compose.ui.geometry.Offset(size.width * 0.65f, size.height * 0.5f),
                    end = androidx.compose.ui.geometry.Offset(size.width * 0.35f, size.height * 0.7f),
                    strokeWidth = stroke,
                )
            }
        }
    }
}

@Composable
private fun MarqueeMotto(modifier: Modifier = Modifier) {
    val motto = stringResource(R.string.about_motto)
    val transition = rememberInfiniteTransition(label = "motto")
    val shift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 14000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "mottoShift",
    )
    val offsetPx = with(LocalDensity.current) { 60.dp.toPx() }
    Box(modifier = modifier.padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.text.BasicText(
            text = motto,
            style = TextStyle(
                color = ComponentTokens.textTertiary,
                fontSize = 14.sp,
                textAlign = TextAlign.Center,
            ),
            modifier = Modifier
                .graphicsLayer { translationX = (shift - 0.5f) * offsetPx }
                .semantics { contentDescription = motto },
        )
    }
}
