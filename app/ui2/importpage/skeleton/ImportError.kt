package io.legado.app.ui2.importpage.skeleton

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.legado.app.ui2.skin.compose.LocalSkin

/**
 * 导入页失败态：编码错误 / 文件损坏 / 权限不足三套措辞，不共用一段文案。
 *
 * 归类按 [msg] 关键词：
 *  - 含「编码」「乱码」→ 编码错误，副文案提示换文本编码；
 *  - 含「损坏」「破损」「解析失败」→ 文件损坏，副文案提示文件不可读；
 *  - 含「权限」「拒绝访问」→ 权限不足，副文案提示授予存储权限；
 * 其余视为通用导入失败，副文案回显 [msg] 原文。
 * 底部给「重试」按钮触发 [onRetry]；标题取 warn 色，颜色不硬编码。
 */
@Composable
fun ImportError(
    msg: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val spec = LocalSkin.current
    val (title, sub) = classify(msg)

    Column(
        modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        BasicText(
            text = title,
            style = TextStyle(
                color = Color(spec.palette.warn),
                fontWeight = FontWeight(spec.type.displayWeight),
            ),
        )
        Spacer(Modifier.height(8.dp))
        BasicText(
            text = sub,
            style = TextStyle(color = Color(spec.palette.textSecondary)),
        )
        Spacer(Modifier.height(16.dp))
        Box(
            Modifier
                .background(Color(spec.palette.accent))
                .padding(horizontal = 18.dp, vertical = 10.dp)
                .clickable(onClick = onRetry),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(
                text = "重试",
                style = TextStyle(color = Color(spec.palette.textPrimary)),
            )
        }
    }
}

/** 按关键词归三类失败；未命中返回通用兜底。 */
private fun classify(msg: String): Pair<String, String> = when {
    ENCODING_KEYWORDS.any { msg.contains(it) } ->
        "编码错误" to "换一个文本编码再试，或改用自动识别。"
    CORRUPT_KEYWORDS.any { msg.contains(it) } ->
        "文件损坏" to "该文件无法解析，请换一份副本重试。"
    PERMISSION_KEYWORDS.any { msg.contains(it) } ->
        "权限不足" to "授予存储 / 文件访问权限后再重试。"
    msg.isBlank() -> "导入失败" to "导入过程出现异常，请稍后重试。"
    else -> "导入失败" to msg
}

private val ENCODING_KEYWORDS = listOf("编码", "乱码")
private val CORRUPT_KEYWORDS = listOf("损坏", "破损", "解析失败")
private val PERMISSION_KEYWORDS = listOf("权限", "拒绝访问")
