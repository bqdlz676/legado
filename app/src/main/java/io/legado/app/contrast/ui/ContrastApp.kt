package io.legado.app.contrast.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import io.legado.app.contrast.data.Book
import io.legado.app.contrast.data.SeedRepository
import io.legado.app.contrast.design.Tokens

/** 对照版六屏：书架 → 阅读 → 气泡/纪年卡；纪年表；工艺折叠实验；推演沙盘。 */
sealed class Screen {
    data object Shelf : Screen()
    data class Reader(val book: Book) : Screen()
    data object Chronology : Screen()
    data object CraftLab : Screen()
    data object Sim : Screen()
}

@Composable
fun ContrastApp() {
    val ctx = LocalContext.current
    val repo = remember { SeedRepository(ctx.applicationContext) }
    var screen by remember { mutableStateOf<Screen>(Screen.Shelf) }

    Box(
        Modifier
            .fillMaxSize()
            .background(Tokens.BgPage),
    ) {
        when (val s = screen) {
            is Screen.Shelf -> ShelfScreen(
                repo = repo,
                onOpen = { screen = Screen.Reader(it) },
                onChronology = { screen = Screen.Chronology },
                onCraft = { screen = Screen.CraftLab },
                onSim = { screen = Screen.Sim },
            )
            is Screen.Reader -> ReaderScreen(
                repo = repo,
                book = s.book,
                onBack = { screen = Screen.Shelf },
                onChronology = { screen = Screen.Chronology },
            )
            is Screen.Chronology -> ChronologyScreen(repo, onBack = { screen = Screen.Shelf })
            is Screen.CraftLab -> CraftLabScreen(onBack = { screen = Screen.Shelf })
            is Screen.Sim -> SimScreen(onBack = { screen = Screen.Shelf })
        }
    }
}