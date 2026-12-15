package io.legado.app.contrast.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.legado.app.contrast.data.Disambiguator
import io.legado.app.contrast.data.SeedRepository
import io.legado.app.contrast.design.Tokens

@Composable
fun ChronologyScreen(repo: SeedRepository, onBack: () -> Unit) {
    val eras = repo.eras()
    Column(
        Modifier
            .fillMaxSize()
            .background(Tokens.BgPage)
            .padding(horizontal = Tokens.SPACE_PAGE.dp),
    ) {
        Spacer(Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            InkText(
                "‹ 书架",
                Modifier
                    .tapable(onBack)
                    .padding(vertical = 6.dp),
                color = Tokens.TextSecondary,
                sizeSp = 15f,
            )
            Spacer(Modifier.weight(1f))
            InkText("春秋纪年", sizeSp = 17f, weight = FontWeight.SemiBold)
            Spacer(Modifier.weight(1f))
            Spacer(Modifier.width(44.dp))
        }
        Spacer(Modifier.height(12.dp))
        InkDivider()
        if (eras.isEmpty()) {
            CenterHint("纪年表缺失 · 已兜底")
        } else {
            Column(
                Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
            ) {
                eras.forEach { e ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            InkText(e.label, sizeSp = 16f, weight = FontWeight.SemiBold)
                            InkText(
                                "${e.state}国 · ${e.ruler} · ${Disambiguator.confidenceLabel(e.confidence)}",
                                color = Tokens.TextTertiary,
                                sizeSp = 11f,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            InkText("前${e.yearBce}年", color = Tokens.TextAccent, sizeSp = 15f, weight = FontWeight.SemiBold)
                            InkText("${e.ganzhi} · ${e.zodiac}", color = Tokens.BrandCopper, sizeSp = 12f)
                        }
                    }
                    InkDivider()
                }
                Spacer(Modifier.height(10.dp))
                InkText(
                    "换算口径：公元 4 年为甲子年；公元前 n 年取天文年 1−n 推六十甲子（已与 calendar/ganzhi_years.tsv 交叉验证）。",
                    color = Tokens.TextTertiary,
                    sizeSp = 11f,
                    lineHeightSp = 17f,
                )
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}