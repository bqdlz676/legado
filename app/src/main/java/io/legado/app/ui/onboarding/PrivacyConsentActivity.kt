package io.legado.app.ui.onboarding

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.legado.app.R
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.contract.ComponentSystemParams
import io.legado.app.ui.main.MainActivity
import io.legado.app.ui.widget.dialog.TextDialog
import io.legado.app.ui2.skin.compose.LocalSkin
import io.legado.app.ui2.skin.compose.SkinProvider
import io.legado.app.ui2.skin.model.SkinId
import io.legado.app.ui2.skin.model.SkinPalette
import io.legado.app.ui2.skin.spec.SkinRegistry
import io.legado.app.ui2.typo.typeface.TypographyTokens
import io.legado.app.utils.showDialogFragment
import io.legado.app.utils.toastOnUi

/**
 * 落文 · 首次启动隐私同意宿主（ui/onboarding 独占）。
 *
 * 〔入口〕由 [MainActivity] 首启入口按 [AppConfig.privacyConsentAgreed] 判定拦截：未同意
 * （或落库政策版本低于当前 [AppConfig.privacyPolicyVersion]）先落本页；同意回跳 MainActivity，
 * 再由其走既有 onboardingSeen 三步引导判定。已同意用户不经过本页，现有启动路径不变。
 *
 * 〔内容〕要点摘要逐条对应 `assets/privacyPolicy.md`；全文查看走既有 TextDialog（MD 模式），
 * 与设置页 showMdAsset 同一渲染通道，不另起阅读器。
 *
 * 〔兜底〕偏好读写在 AppConfig 侧 runCatching 收口：读失败按未同意处理，不崩、不循环弹窗；
 * 「暂不同意」与返回键等同退出应用（finishAffinity），不调 System.exit 强杀进程。
 */
class PrivacyConsentActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val skin = SkinRegistry.byId(SkinId(AppConfig.uiSkinId))
            SkinProvider(skin = skin) {
                PrivacyConsentScreen(
                    onAgree = ::agree,
                    onDecline = ::decline,
                    onShowPolicy = ::showFullPolicy,
                )
            }
        }
    }

    /** 同意：落库版本号与时间戳（失败静默），回跳主壳；主壳再判定是否展示三步引导。 */
    private fun agree() {
        AppConfig.recordPrivacyConsentAgreed()
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    /** 暂不同意：结束整栈退出，不杀进程；下次启动仍落本页征询。 */
    private fun decline() {
        finishAffinity()
    }

    /** 全文查看：同口径读取 assets 内 MD，走既有 TextDialog MD 模式展示。 */
    private fun showFullPolicy() {
        runCatching {
            val md = String(assets.open(PRIVACY_POLICY_ASSET).readBytes())
            showDialogFragment(TextDialog(getString(R.string.privacy_policy), md, TextDialog.Mode.MD))
        }.onFailure {
            toastOnUi(R.string.error_read_file)
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        decline()
    }

    private companion object {
        const val PRIVACY_POLICY_ASSET = "privacyPolicy.md"
    }
}

/**
 * 隐私同意画面。
 *
 * @param onAgree 勾选后点击「同意并继续」的收口回调
 * @param onDecline 点击「暂不同意」（或返回键）的退出回调
 * @param onShowPolicy 点击「查看完整协议」的回调，由宿主落 TextDialog
 */
@Composable
private fun PrivacyConsentScreen(
    onAgree: () -> Unit,
    onDecline: () -> Unit,
    onShowPolicy: () -> Unit,
) {
    var checked by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val palette = LocalSkin.current.palette
    val title = stringResource(R.string.privacy_consent_title)
    val viewFullLabel = stringResource(R.string.privacy_consent_view_full)
    val checkboxLabel = stringResource(R.string.privacy_consent_checkbox)
    val agreeLabel = stringResource(R.string.privacy_consent_agree)
    val declineLabel = stringResource(R.string.privacy_consent_decline)
    val declineHint = stringResource(R.string.privacy_consent_decline_hint)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(palette.paperBase)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    horizontal = ComponentTokens.spaceXl,
                    vertical = ComponentTokens.spaceXl,
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Top,
        ) {
            BasicText(
                text = title,
                style = TypographyTokens.toTextStyle(
                    TypographyTokens.TITLE,
                    Color(palette.textPrimary),
                ),
                modifier = Modifier.semantics { this.contentDescription = title },
            )

            Spacer(Modifier.height(ComponentTokens.spaceLg))

            // 要点摘要：逐条对应隐私政策 md；条目与口径以 md 为准，不在此另存第二套全文。
            Column(
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceMd),
                modifier = Modifier.fillMaxWidth(),
            ) {
                ConsentBullet(R.string.privacy_consent_summary_local, palette)
                ConsentBullet(R.string.privacy_consent_summary_crash, palette)
                ConsentBullet(R.string.privacy_consent_summary_network, palette)
                ConsentBullet(R.string.privacy_consent_summary_script, palette)
            }

            Spacer(Modifier.height(ComponentTokens.spaceMd))

            PolicyLinkButton(label = viewFullLabel, onClick = onShowPolicy)

            Spacer(Modifier.weight(1f))

            ConsentCheckRow(
                label = checkboxLabel,
                checked = checked,
                onToggle = { checked = !checked },
                palette = palette,
            )

            Spacer(Modifier.height(ComponentTokens.spaceMd))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GhostConsentButton(
                    label = declineLabel,
                    contentDescription = declineLabel,
                    onClick = onDecline,
                )
                PrimaryConsentButton(
                    label = agreeLabel,
                    contentDescription = agreeLabel,
                    enabled = checked,
                    onClick = onAgree,
                    onDisabled = { context.toastOnUi(R.string.privacy_consent_check_required) },
                )
            }

            Spacer(Modifier.height(ComponentTokens.spaceSm))

            BasicText(
                text = declineHint,
                style = TypographyTokens.toTextStyle(
                    TypographyTokens.BODY,
                    Color(palette.textTertiary),
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { this.contentDescription = declineHint },
            )
        }
    }
}

/** 摘要条目：暖金圆点 + 说明文字，左对齐竖排。 */
@Composable
private fun ConsentBullet(
    textRes: Int,
    palette: SkinPalette,
) {
    val text = stringResource(textRes)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { this.contentDescription = text },
        horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceSm),
        verticalAlignment = Alignment.Top,
    ) {
        BasicText(
            text = "·",
            style = TypographyTokens.toTextStyle(
                TypographyTokens.BODY,
                Color(palette.gold1),
            ),
        )
        BasicText(
            text = text,
            style = TypographyTokens.toTextStyle(
                TypographyTokens.BODY,
                Color(palette.textSecondary),
            ),
        )
    }
}

/** 全文查看入口：纸底描边小按钮，文字暖金。 */
@Composable
private fun PolicyLinkButton(
    label: String,
    onClick: () -> Unit,
) {
    val palette = LocalSkin.current.palette
    Box(
        modifier = Modifier
            .heightIn(min = ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp)
            .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
            .background(Color(palette.paperRaised))
            .semantics { this.contentDescription = label }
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
                Color(palette.gold1),
            ),
        )
    }
}

/** 勾选行：整行可点；方框选中暖金实心，未选纸底描边。 */
@Composable
private fun ConsentCheckRow(
    label: String,
    checked: Boolean,
    onToggle: () -> Unit,
    palette: SkinPalette,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp)
            .semantics { this.contentDescription = label }
            .clickable(onClick = onToggle)
            .padding(vertical = ComponentTokens.spaceSm),
        horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceMd),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(ComponentTokens.spaceMd)
                .clip(RoundedCornerShape(ComponentTokens.pillRadius))
                .background(if (checked) Color(palette.gold1) else Color(palette.paperRaised))
                .border(
                    1.dp,
                    Color(palette.strokeHairline),
                    RoundedCornerShape(ComponentTokens.pillRadius),
                ),
        )
        BasicText(
            text = label,
            style = TypographyTokens.toTextStyle(
                TypographyTokens.BODY,
                Color(palette.textPrimary),
            ),
        )
    }
}

/** 次要动作：纸底描边，墨色文字（暂不同意）。 */
@Composable
private fun GhostConsentButton(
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

/** 主要动作：暖金底墨字；未勾选时置灰，点按提示先勾选。 */
@Composable
private fun PrimaryConsentButton(
    label: String,
    contentDescription: String,
    enabled: Boolean,
    onClick: () -> Unit,
    onDisabled: () -> Unit = {},
) {
    val palette = LocalSkin.current.palette
    Box(
        modifier = Modifier
            .heightIn(min = ComponentSystemParams.MIN_TOUCH_TARGET_DP.dp)
            .clip(RoundedCornerShape(ComponentTokens.buttonRadius))
            .background(
                if (enabled) Color(palette.gold1) else Color(palette.paperRaised),
            )
            .semantics { this.contentDescription = contentDescription }
            .clickable { if (enabled) onClick() else onDisabled() }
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
                Color(if (enabled) palette.textPrimary else palette.textSecondary),
            ),
        )
    }
}
