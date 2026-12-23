package io.legado.app.ui2.skin.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import io.legado.app.help.config.AppConfig
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.contract.ComponentSystemParams
import io.legado.app.ui2.skin.model.SkinId
import io.legado.app.ui2.skin.model.SkinPalette
import io.legado.app.ui2.skin.spec.BuiltinSkins
import io.legado.app.ui2.skin.spec.SkinRegistry

/**
 * 皮肤选择页：内置皮肤一套一张预览卡（见 [SkinPreviewCard]），卡内配色各取自身 palette。
 *
 * 数据源唯一：[SkinRegistry.all]（即 [BuiltinSkins.all]），页面不另存第二份清单。
 * 点选走既有链路：写既有偏好键 [AppConfig.uiSkinId]（无新存储），宿主读取面按
 * `SkinRegistry.byId(SkinId(AppConfig.uiSkinId))` 回落；[onPick] 把命中 [SkinId] 上交宿主衔接。
 * 页头取向副题词组逐字取自 BuiltinSkins 各套 KDoc，不在此另造取向描述。
 */
@Composable
fun SkinPickerScreen(
    currentSkinId: String,
    onPick: (SkinId) -> Unit,
    modifier: Modifier = Modifier,
) {
    val current = LocalSkin.current
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Color(current.palette.paperBase)),
    ) {
        Column(Modifier.fillMaxSize()) {
            Header(
                subtitle = HEADER_SUBTITLE,
                palette = current.palette,
                modifier = Modifier.padding(
                    start = ComponentTokens.spaceXl,
                    end = ComponentTokens.spaceXl,
                    top = ComponentTokens.spaceLg,
                    bottom = ComponentTokens.spaceMd,
                ),
            )
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                modifier = Modifier.fillMaxSize(),
                horizontalArrangement = Arrangement.spacedBy(ComponentTokens.spaceLg),
                verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceLg),
                contentPadding = PaddingValues(
                    horizontal = ComponentTokens.spaceXl,
                    vertical = ComponentTokens.spaceMd,
                ),
            ) {
                items(items = SkinRegistry.all, key = { it.id.value }) { builtin ->
                    SkinPreviewCard(
                        spec = builtin,
                        selected = builtin.id.value == currentSkinId,
                        onPick = {
                            // 既有皮肤切换链路：落既有偏好键 AppConfig.uiSkinId，无新存储。
                            AppConfig.uiSkinId = builtin.id.value
                            onPick(builtin.id)
                        },
                    )
                }
            }
        }
    }
}

/** 页头：标题墨色 textPrimary，取向副题 textSecondary，色值取当前皮肤色板。 */
@Composable
private fun Header(
    subtitle: String,
    palette: SkinPalette,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(ComponentTokens.spaceXs),
    ) {
        BasicText(
            text = HEADER_TITLE,
            style = TextStyle(
                color = Color(palette.textPrimary),
                fontSize = 22.sp,
                fontFamily = InkFonts.composeTitleFamily,
                fontWeight = FontWeight(ComponentSystemParams.WEIGHT_TITLE),
            ),
        )
        BasicText(
            text = subtitle,
            style = TextStyle(
                color = Color(palette.textSecondary),
                fontSize = 13.sp,
                fontFamily = InkFonts.composeFamily,
                fontWeight = FontWeight(ComponentSystemParams.WEIGHT_BODY),
            ),
        )
    }
}

private const val HEADER_TITLE = "皮肤"

/** 取向副题：暗底绢帛·暖金描边 / 亮底暖白·淡墨细描·金墨仅作点题，词面取自 KDoc。 */
private const val HEADER_SUBTITLE = "暗底绢帛暖金描边，亮底暖白淡墨细描；金墨仅作点题。"

@androidx.compose.ui.tooling.preview.Preview(showBackground = true, name = "宣纸素白·亮")
@Composable
private fun RicePaperPurePickerPreview() {
    SkinProvider(skin = BuiltinSkins.ricePaperPure) {
        SkinPickerScreen(currentSkinId = BuiltinSkins.ricePaperPure.id.value, onPick = {})
    }
}
