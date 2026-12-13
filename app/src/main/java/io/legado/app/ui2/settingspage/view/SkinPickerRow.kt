package io.legado.app.ui2.settingspage.view

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.components.ComponentTokens
import io.legado.app.ui.components.EasternTokens
import io.legado.app.ui2.skin.spec.BuiltinSkins

/**
 * 内置皮肤色板排（落文语言）：绢帛墨金 / 青瓷夜雨 / 宣纸素白三套，缩略方块自绘。
 *
 * 状态与点击后果：
 *  - [currentSkinId] 与内置皮肤 `SkinId.value` 比对，命中者描金边；
 *  - 点按方块经 [onPick] 回传皮肤 id；运行时真正落皮肤由
 *    [io.legado.app.ui2.skin.compose.SkinSwitcher] 接皮肤层完成，本件不直接改全局配色。
 *  - 缩略块取各皮肤自身色板（paperRaised 底 + gold1 / ink3 色块），便于一眼分辨取向。
 */
@Composable
fun SkinPickerRow(
    currentSkinId: String,
    onPick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        BuiltinSkins.all.forEach { builtin ->
            val selected = builtin.id.value == currentSkinId
            Column(
                Modifier
                    .semantics { contentDescription = builtin.name }
                    .clickable { onPick(builtin.id.value) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(
                    Modifier
                        .size(56.dp)
                        .background(
                            Color(builtin.palette.paperRaised),
                            RoundedCornerShape(10.dp),
                        )
                        .border(
                            width = if (selected) 2.dp else 1.dp,
                            color = if (selected) ComponentTokens.brandGold
                            else EasternTokens.goldStroke,
                            shape = RoundedCornerShape(10.dp),
                        ),
                ) {
                    Row(
                        Modifier
                            .align(Alignment.BottomStart)
                            .padding(6.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(
                            Modifier
                                .size(14.dp)
                                .background(
                                    Color(builtin.palette.gold1),
                                    RoundedCornerShape(3.dp),
                                ),
                        )
                        Box(
                            Modifier
                                .size(14.dp)
                                .background(
                                    Color(builtin.palette.ink3),
                                    RoundedCornerShape(3.dp),
                                ),
                        )
                    }
                }
                BasicText(
                    text = builtin.name,
                    style = TextStyle(
                        color = ComponentTokens.textSecondary,
                        fontSize = 11.sp,
                    ),
                )
            }
        }
    }
}
