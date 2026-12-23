package io.legado.app.ui.map.globe.astro.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.ui.book.read.ink.InkFonts
import io.legado.app.ui.card.CardBase
import io.legado.app.ui.card.CardState
import io.legado.app.ui.map.globe.GlobeTokens
import io.legado.app.ui.map.globe.astro.contract.SkyParams
import io.legado.app.ui.map.globe.astro.cosmo.CosmoState
import io.legado.app.ui.map.globe.astro.cosmo.Yueling

/**
 * 月令卡（N-020 道相侧；复用 [SkySheet]「头部 + 正文行 + 出处行」三区骨架，不复用其 starId / StarStore 参数）。
 *
 * 〔卡体分层（§4.7.1）〕半屏 Sheet 壳圆角 20dp（[SkyParams.SHEET_RADIUS_DP]）；卡体走既有 [CardBase]，
 * 圆角 16dp 全态统一；两层圆角不混。五态复用卡片基座，不新造空卡。
 *
 * 〔文献宿 / 今测宿两列分开（冲突 4 第 1/4 条）〕第一列「文献宿」逐字照录《礼记·月令》，
 * 不换算、不改正；第二列「今测宿」由当前太阳黄经对照距度推算，一期精度不足置 null，
 * 标「今测待核」，不编宿名。禁把文献宿当今测宿。
 *
 * 〔空态（§4.4 第 6 条）〕缺字段正文行不渲染；出处行必填；无书库原文时「读原文」行不展示死按钮。
 *
 * @param state 当前道相状态；null = 未入道相，卡体不渲染。
 * @param onDismiss 关闭意图回调；组件自身不改选中态 / 相机，关闭后状态一致性由宿主保证。
 * @param modifier 外层修饰符（半屏位置 / 宽度由宿主布局决定）。
 */
@Composable
fun YuelingSheet(
    state: CosmoState?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val yue: Yueling.Yueling? = state?.yueLing

    Column(
        modifier = modifier
            .fillMaxWidth()
            .shadow(
                elevation = 12.dp,
                shape = RoundedCornerShape(SkyParams.SHEET_RADIUS_DP.dp),
                ambientColor = Color(GlobeTokens.colorGlow),
                spotColor = Color(GlobeTokens.colorGlow),
            )
            .background(
                Color(GlobeTokens.bgOverlay),
                RoundedCornerShape(SkyParams.SHEET_RADIUS_DP.dp),
            )
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(SkyParams.LIST_SPACING_DP.dp),
    ) {
        CardBase(state = CardState.Default, modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(SkyParams.LIST_SPACING_DP.dp),
            ) {
                // 标题 16sp / brandGold（§4.2.7 卡标题字号）。
                BasicText(
                    text = titleOf(state, yue),
                    style = TextStyle(
                        color = Color(GlobeTokens.brandGold),
                        fontSize = SkyParams.SHEET_TITLE_FONT_SP.sp,
                        fontFamily = InkFonts.composeTitleFamily,
                    ),
                )

                // 星象两列：文献宿（原文逐字）与今测宿（待核）分开，互不替代（冲突 4）。
                StarRow(yue)

                // 其余全谱行：空字段不渲染对应行（§4.4 第 6 条）。
                yue?.let { row ->
                    BodyRow("帝神", listOfNotNull(row.emperor, row.spirit).joinToString(" · "))
                    BodyRow("五行", listOfNotNull(row.element, row.dominantElement).joinToString(" / "))
                    BodyRow("其日", listOfNotNull(row.ganzhiDayNote, row.wuxingDay).joinToString(" · "))
                    BodyRow("音律", lüLine(state))
                    row.number.takeIf { it.isNotEmpty() }?.let { BodyRow("其数", it) }
                    row.taste.takeIf { it.isNotEmpty() }?.let { BodyRow("其味", it) }
                    row.odor.takeIf { it.isNotEmpty() }?.let { BodyRow("其臭", it) }
                    row.sacrifice.takeIf { it.isNotEmpty() }?.let { BodyRow("其祀", it) }
                    row.attireColor.takeIf { it.isNotEmpty() }?.let { BodyRow("服色", it) }
                    row.grain.takeIf { it.isNotEmpty() }?.let { BodyRow("食谷", it) }
                    row.hou.filter { it.isNotEmpty() }.let { if (it.isNotEmpty()) BodyRow("物候", it.joinToString("、")) }
                    row.edict.takeIf { it.isNotEmpty() }?.let { BodyRow("行令", it) }
                }

                // 出处行 14sp / textTertiary：弱化不缩字号（§4.2.7 出处字号同正文）。
                yue?.sourceRef?.takeIf { it.isNotEmpty() }?.let { source ->
                    BasicText(
                        text = source,
                        style = TextStyle(
                            color = Color(GlobeTokens.textTertiary),
                            fontSize = SkyParams.SHEET_SOURCE_FONT_SP.sp,
                            fontFamily = InkFonts.composeFamily,
                        ),
                    )
                }
            }
        }

        // 8dp 是规格间距下限（切片-27 §4.7.7），4dp 会压掉行间呼吸，这里拉回下限。
        Spacer(Modifier.height(8.dp))

        // 关闭入口：只回传意图，不触碰选中态与相机（体例对齐 SkySheet）。
        Row(
            modifier = Modifier
                .align(Alignment.End)
                .clickable(onClick = onDismiss),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicText(
                text = "关闭",
                style = TextStyle(
                    color = Color(GlobeTokens.textSecondary),
                    fontSize = SkyParams.SHEET_BODY_FONT_SP.sp,
                    fontFamily = InkFonts.composeFamily,
                ),
            )
        }
    }
}

/** 卡标题：月次 · 起首节气；月令条目缺失时回退当前节气名，不留空白标题。 */
private fun titleOf(state: CosmoState?, yue: Yueling.Yueling?): String {
    val term = state?.jieqi?.name.orEmpty()
    val month = yue?.monthName.orEmpty()
    return listOf(month, term).filter { it.isNotEmpty() }.joinToString(" · ").ifEmpty { "月令" }
}

/** 音律行：律名 + 三分损益通行比（仅文字展示，不合成音高；冲突 19）。 */
private fun lüLine(state: CosmoState?): String {
    val lü = state?.lü ?: return ""
    val ratio = String.format("%.4f", lü.relativeRatio)
    return "${lü.lüName} · 比 $ratio"
}

/** 星象两列：文献宿逐字照录；今测宿 null 标「今测待核」，不拿文献宿顶替（冲突 4 第 4 条）。 */
@Composable
private fun StarRow(yue: Yueling.Yueling?) {
    Row(horizontalArrangement = Arrangement.spacedBy(SkyParams.LIST_SPACING_DP.dp)) {
        StarColumn(
            label = "文献宿",
            value = yue?.documentaryXiu?.takeIf { it.isNotEmpty() } ?: "—",
            modifier = Modifier.weight(1f),
        )
        StarColumn(
            label = "今测宿",
            value = yue?.todayXiu?.takeIf { it.isNotEmpty() } ?: "今测待核",
            modifier = Modifier.weight(1f),
        )
    }
}

/** 单列星象：标签 tertiary 14sp，值 primary 14sp；字号不低于 14sp（§4.7.6）。 */
@Composable
private fun StarColumn(label: String, value: String, modifier: Modifier = Modifier) {
    // 标签与值之间 8dp：既守住规格间距下限，也让两列在 14sp 下不粘成一段。
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        BasicText(
            text = label,
            style = TextStyle(
                color = Color(GlobeTokens.textTertiary),
                fontSize = SkyParams.SHEET_BODY_FONT_SP.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
        BasicText(
            text = value,
            style = TextStyle(
                color = Color(GlobeTokens.textPrimary),
                fontSize = SkyParams.SHEET_BODY_FONT_SP.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
    }
}

/** 单行正文：标签 14sp 辅助色，值 14sp 正文色；体例对齐 SkySheet.BodyRow。 */
@Composable
private fun BodyRow(label: String, value: String) {
    if (value.isEmpty()) return
    Row(verticalAlignment = Alignment.CenterVertically) {
        BasicText(
            text = label,
            style = TextStyle(
                color = Color(GlobeTokens.textTertiary),
                fontSize = SkyParams.SHEET_BODY_FONT_SP.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
        // 标签与值间距取 8dp 下限：6dp 在 14sp 下会让「日在营室」与值挤在一起。
        Spacer(Modifier.width(8.dp))
        BasicText(
            text = value,
            style = TextStyle(
                color = Color(GlobeTokens.textPrimary),
                fontSize = SkyParams.SHEET_BODY_FONT_SP.sp,
                fontFamily = InkFonts.composeFamily,
            ),
        )
    }
}
