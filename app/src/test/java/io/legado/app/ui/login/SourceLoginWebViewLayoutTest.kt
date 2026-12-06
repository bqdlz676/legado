package io.legado.app.ui.login

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * C8 迁移后静态契约：WebView 登录页由旧 Fragment + 旧布局改为 Compose 屏 [WebViewLoginScreen]。断言语义不变：
 * - 根背景取运行时主题色，不得用静态色覆盖用户所选背景；
 * - WebView 根容器跟随系统栏 / 输入法内边距，不被遮挡。
 */
class SourceLoginWebViewLayoutTest {

    @Test
    fun `web login root paints the runtime theme background`() {
        val screen = readProjectFile(
            "src/main/java/io/legado/app/ui/login/WebViewLoginScreen.kt"
        )

        assertFalse(
            "Web login must not override the user-selected background with a static color",
            screen.contains("android:background=\"@color/background\"") ||
                screen.contains("Color(0x")
        )
        assertTrue(
            "Web login must paint an opaque runtime theme background",
            screen.contains("ComponentTokens.bgPage")
        )
    }

    @Test
    fun `web view roots stay above system bars and keyboard`() {
        val sources = listOf(
            readProjectFile("src/main/java/io/legado/app/ui/login/WebViewLoginScreen.kt"),
            readProjectFile("src/main/java/io/legado/app/ui/browser/WebViewActivity.kt"),
        )

        sources.forEach { source ->
            assertTrue(source.contains("setOnApplyWindowInsetsListenerCompat"))
            assertTrue(
                source.contains(
                    "WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime()"
                )
            )
            assertTrue(source.contains("bottomPadding = windowInsets.getInsets(typeMask).bottom"))
        }
    }

    private fun readProjectFile(pathInApp: String): String {
        return sequenceOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull(File::isFile)
            ?.readText()
            .orEmpty()
    }
}
