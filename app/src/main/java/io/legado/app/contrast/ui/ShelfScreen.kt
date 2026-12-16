package io.legado.app.contrast.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.legado.app.contrast.data.Book
import io.legado.app.contrast.data.SeedRepository
import io.legado.app.contrast.design.Tokens
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun ShelfScreen(
    repo: SeedRepository,
    onOpen: (Book) -> Unit,
    onChronology: () -> Unit,
    onCraft: () -> Unit,
    onSim: () -> Unit,
) {
    var query by remember { mutableStateOf("") }
    val q = query.trim()
    val filtered = repo.books.filter {
        q.isBlank() || it.title.contains(q) || it.blurb.contains(q) || it.author.contains(q)
    }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Tokens.SPACE_PAGE.dp),
    ) {
        Spacer(Modifier.height(24.dp))

        // 页眉：大字「落文」+ 对照朱印 + 落款小字 + 右侧竖排「春秋」
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    InkText("落文", sizeSp = 36f, weight = FontWeight.Bold, lineHeightSp = 42f, letterSpacingSp = 3f)
                    Spacer(Modifier.width(10.dp))
                    SealBadge("对照")
                }
                Spacer(Modifier.height(4.dp))
                InkText(
                    "读其文 · 知其人 · 通其时",
                    color = Tokens.TextTertiary,
                    sizeSp = 12f,
                    lineHeightSp = 17f,
                    letterSpacingSp = 1.5f,
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier
                        .width(1.dp)
                        .height(18.dp)
                        .background(Tokens.BrandGold.copy(alpha = 0.7f)),
                )
                Spacer(Modifier.height(4.dp))
                InkText("春秋", color = Tokens.BrandCopper, sizeSp = 10f, lineHeightSp = 13f, letterSpacingSp = 1f)
                InkText("卷帙", color = Tokens.TextTertiary, sizeSp = 10f, lineHeightSp = 13f, letterSpacingSp = 1f)
            }
        }
        Spacer(Modifier.height(18.dp))

        // 搜索：宣纸面 + 细边 + 「寻」字章
        Row(
            Modifier
                .fillMaxWidth()
                .height(46.dp)
                .clip(RoundedCornerShape(Tokens.RADIUS_CARD.dp))
                .background(Tokens.BgSurface.copy(alpha = 0.82f))
                .border(1.dp, Tokens.ColorDivider, RoundedCornerShape(Tokens.RADIUS_CARD.dp))
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .width(22.dp)
                    .height(22.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Tokens.BrandCopper.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center,
            ) {
                InkText("寻", color = Tokens.BrandCopper, sizeSp = 12f, weight = FontWeight.Bold, lineHeightSp = 15f)
            }
            Spacer(Modifier.width(10.dp))
            Box(Modifier.weight(1f)) {
                if (query.isEmpty()) {
                    InkText("搜书 · 试「左传」「论语」", color = Tokens.TextTertiary, sizeSp = 13f, lineHeightSp = 18f)
                }
                BasicTextField(
                    value = query,
                    onValueChange = { query = it },
                    textStyle = TextStyle(
                        color = Tokens.TextPrimary,
                        fontSize = 13.sp,
                        fontFamily = FontFamily.Serif,
                    ),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (query.isNotEmpty()) {
                InkText(
                    "清",
                    Modifier
                        .inkButton({ query = "" }, RoundedCornerShape(4.dp))
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    color = Tokens.TextTertiary,
                    sizeSp = 12f,
                )
            }
        }
        Spacer(Modifier.height(20.dp))

        if (filtered.isEmpty()) {
            // 空态：给说明 + 给出路（GL-022 不留白屏）
            InkPanel(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(Tokens.SPACE_CARD.dp)) {
                    InkText("未找到「$q」", sizeSp = 15f, weight = FontWeight.SemiBold)
                    Spacer(Modifier.height(Tokens.SPACE_S.dp))
                    InkText(
                        "内置两卷选本：春秋左传·选、论语·选。清空搜索即可回到书架。",
                        color = Tokens.TextSecondary,
                        sizeSp = 12f,
                        lineHeightSp = 19f,
                    )
                    Spacer(Modifier.height(10.dp))
                    InkText(
                        "清空搜索",
                        Modifier
                            .inkButton({ query = "" }, RoundedCornerShape(Tokens.RADIUS_CHIP.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        color = Tokens.TextAccent,
                        sizeSp = 13f,
                    )
                }
            }
        } else {
            SectionLabel("书架", "共 ${filtered.size} 卷 · 线装竖排")
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                filtered.forEach { book ->
                    BookCard(book, Modifier.weight(1f)) { onOpen(book) }
                }
            }
            Spacer(Modifier.height(24.dp))

            SectionLabel("器物", "点字出注 · 干支可考 · 沙盘推演")
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                EntryCard("纪年", "春秋 · 干支年表", Modifier.weight(1f), kind = 0, onClick = onChronology)
                EntryCard("推演沙盘", "垓下 · 长平", Modifier.weight(1f), kind = 1, onClick = onSim)
            }
            Spacer(Modifier.height(12.dp))
            CraftEntryCard(onClick = onCraft)
        }

        Spacer(Modifier.height(18.dp))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            InkText("点书入卷 · 点字出注 · 空白处翻页", color = Tokens.TextTertiary, sizeSp = 11f, lineHeightSp = 16f, letterSpacingSp = 1f)
        }
        Spacer(Modifier.height(16.dp))
    }
}

/** 线装书封卡：左书脊 + 四眼订线 + 双线版框 + 题签竖排书名 + 朱砂卷印。 */
@Composable
private fun BookCard(book: Book, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Column(modifier.inkButton(onClick, shape)) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(196.dp)
                .clip(shape),
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                // 封面：宣纸到旧金色的纵向渐层（颜色全部由 Tokens 派生）
                drawRect(
                    Brush.verticalGradient(
                        listOf(
                            lerp(Tokens.BgPage, Tokens.BrandCopper, 0.05f),
                            Tokens.BgSurface,
                            lerp(Tokens.BgSurface, Tokens.BrandCopper, 0.16f),
                        ),
                    ),
                )
                // 左侧书脊布面
                val spineW = w * 0.16f
                drawRect(
                    color = lerp(Tokens.BgSurface, Tokens.TextPrimary, 0.14f),
                    topLeft = Offset(0f, 0f),
                    size = Size(spineW, h),
                )
                drawLine(
                    Tokens.BrandGold.copy(alpha = 0.55f),
                    Offset(spineW, 0f), Offset(spineW, h),
                    strokeWidth = 1f,
                )
                // 四眼订线
                for (i in 0 until 4) {
                    val y = h * (0.16f + i * 0.22f)
                    drawLine(
                        Tokens.BrandGold.copy(alpha = 0.72f),
                        Offset(4f.dp.toPx(), y), Offset(spineW - 4f.dp.toPx(), y),
                        strokeWidth = 1.2f,
                    )
                    drawCircle(Tokens.BgPage, 2.2f.dp.toPx(), Offset(spineW * 0.5f, y))
                    drawCircle(Tokens.BrandCopper, 1.2f.dp.toPx(), Offset(spineW * 0.5f, y))
                }
                // 双线版框
                val fl = spineW + 8f.dp.toPx()
                val fr = w - 8f.dp.toPx()
                val ft = 10f.dp.toPx()
                val fb = h - 10f.dp.toPx()
                drawRect(
                    Tokens.BrandCopper.copy(alpha = 0.35f),
                    Offset(fl, ft), Size(fr - fl, fb - ft), style = Stroke(1f),
                )
                drawRect(
                    Tokens.BrandCopper.copy(alpha = 0.20f),
                    Offset(fl + 3f.dp.toPx(), ft + 3f.dp.toPx()),
                    Size(fr - fl - 6f.dp.toPx(), fb - ft - 6f.dp.toPx()),
                    style = Stroke(0.7f),
                )
            }
            // 题签：竖排书名（去掉间隔号）
            val titleChars = book.title.replace("·", "").split("").filter { it.isNotBlank() }
            Column(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 18.dp, end = 14.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Tokens.BgPage.copy(alpha = 0.92f))
                    .border(1.dp, Tokens.BrandCopper.copy(alpha = 0.55f), RoundedCornerShape(3.dp))
                    .padding(horizontal = 6.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val big = titleChars.size <= 5
                titleChars.forEach { ch ->
                    InkText(
                        ch,
                        sizeSp = if (big) 19f else 17f,
                        weight = FontWeight.Bold,
                        lineHeightSp = if (big) 24f else 21f,
                        color = Tokens.TextPrimary,
                    )
                }
            }
            // 左下：朝代 · 作者
            Column(
                Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 26.dp, bottom = 12.dp, end = 12.dp),
            ) {
                InkText(book.era, color = Tokens.BrandCopper, sizeSp = 10f, lineHeightSp = 14f, letterSpacingSp = 1f)
                InkText(book.author, color = Tokens.TextSecondary, sizeSp = 11f, lineHeightSp = 15f)
            }
            // 朱砂卷印
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(start = 26.dp, top = 14.dp),
            ) {
                Box(
                    Modifier
                        .graphicsLayer { rotationZ = -4f }
                        .clip(RoundedCornerShape(3.dp))
                        .background(Tokens.TextAccent)
                        .padding(horizontal = 5.dp, vertical = 4.dp),
                ) {
                    InkText("卷", color = Tokens.BgPage, sizeSp = 11f, weight = FontWeight.Bold, lineHeightSp = 13f)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        InkText(
            book.blurb,
            color = Tokens.TextTertiary,
            sizeSp = 11f,
            lineHeightSp = 16f,
            modifier = Modifier.padding(horizontal = 2.dp),
        )
    }
}

/** 器物入口卡：kind=0 画干支年轮，kind=1 画远山剪影 + 金脊线 + 朱砂光点。 */
@Composable
private fun EntryCard(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier,
    kind: Int,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(Tokens.RADIUS_CARD.dp)
    Column(
        modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(Tokens.BgSurface, Tokens.BgPage.copy(alpha = 0.8f))))
            .border(1.dp, Tokens.ColorDivider, shape)
            .inkButton(onClick, shape)
            .padding(14.dp),
    ) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(64.dp),
        ) {
            val w = size.width
            val h = size.height
            if (kind == 0) {
                val c = Offset(w * 0.5f, h * 0.55f)
                val r = h * 0.36f
                drawCircle(Tokens.BrandCopper.copy(alpha = 0.55f), r, c, style = Stroke(1.2f))
                drawCircle(Tokens.BrandGold.copy(alpha = 0.5f), r * 0.72f, c, style = Stroke(0.8f))
                for (i in 0 until 12) {
                    val ang = i * (PI / 6.0) - PI / 2.0
                    val p1 = Offset(c.x + cos(ang).toFloat() * r * 0.84f, c.y + sin(ang).toFloat() * r * 0.84f)
                    val p2 = Offset(c.x + cos(ang).toFloat() * r, c.y + sin(ang).toFloat() * r)
                    drawLine(
                        if (i == 6) Tokens.TextAccent else Tokens.BrandCopper.copy(alpha = 0.6f),
                        p1, p2,
                        strokeWidth = if (i == 6) 2.6f else 1f,
                        cap = StrokeCap.Round,
                    )
                }
                drawCircle(Tokens.TextAccent.copy(alpha = 0.22f), r * 0.42f, c)
                drawCircle(Tokens.TextAccent, r * 0.16f, c)
            } else {
                val ridge = Path().apply {
                    moveTo(0f, h)
                    lineTo(0f, h * 0.72f)
                    lineTo(w * 0.18f, h * 0.44f)
                    lineTo(w * 0.32f, h * 0.62f)
                    lineTo(w * 0.52f, h * 0.22f)
                    lineTo(w * 0.68f, h * 0.56f)
                    lineTo(w * 0.84f, h * 0.36f)
                    lineTo(w, h * 0.60f)
                    lineTo(w, h)
                    close()
                }
                drawPath(
                    ridge,
                    Brush.verticalGradient(listOf(Tokens.BrandCopper.copy(alpha = 0.34f), Tokens.BgSurface.copy(alpha = 0.1f))),
                )
                drawLine(
                    Tokens.BrandGold.copy(alpha = 0.85f),
                    Offset(w * 0.52f, h * 0.22f), Offset(w * 0.52f, 2f),
                    strokeWidth = 1.4f,
                    cap = StrokeCap.Round,
                )
                drawCircle(Tokens.BrandGold.copy(alpha = 0.35f), 9f, Offset(w * 0.52f, h * 0.22f))
                drawCircle(Tokens.TextAccent, 3.5f, Offset(w * 0.52f, h * 0.22f))
            }
        }
        Spacer(Modifier.height(6.dp))
        InkText(title, sizeSp = 15f, weight = FontWeight.SemiBold, lineHeightSp = 20f)
        InkText(subtitle, color = Tokens.TextTertiary, sizeSp = 11f, lineHeightSp = 15f)
    }
}

/** 工艺折叠入口：六色颜料样本圆点（茜素红/锑黄/杏黄/灰/沥青/石青）。 */
@Composable
private fun CraftEntryCard(onClick: () -> Unit) {
    val shape = RoundedCornerShape(Tokens.RADIUS_CARD.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.horizontalGradient(listOf(Tokens.BgSurface, Tokens.BgPage.copy(alpha = 0.78f))))
            .border(1.dp, Tokens.ColorDivider, shape)
            .inkButton(onClick, shape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(
            Modifier
                .width(92.dp)
                .height(34.dp),
        ) {
            val cols = listOf(
                Tokens.PigmentAlizarin, Tokens.PigmentAntimony, Tokens.PigmentApricot,
                Tokens.PigmentAshen, Tokens.PigmentAsphalt, Tokens.PigmentAzurite,
            )
            val r = size.height * 0.30f
            val cy = size.height / 2f
            cols.forEachIndexed { i, c ->
                val x = r + i * (size.width - r * 2f) / (cols.size - 1).toFloat()
                drawCircle(Tokens.BgPage, r * 1.2f, Offset(x, cy), style = Stroke(1f))
                drawCircle(c, r, Offset(x, cy))
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            InkText("工艺折叠", sizeSp = 15f, weight = FontWeight.SemiBold, lineHeightSp = 20f)
            InkText("1 个内核 × 6 行物料表", color = Tokens.TextTertiary, sizeSp = 11f, lineHeightSp = 15f)
        }
        InkText("›", color = Tokens.TextAccent, sizeSp = 18f)
    }
}