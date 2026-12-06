package io.legado.app.ui.login

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * C8 迁移后静态契约：登录头弹窗由旧 `alert { }` + 菜单分支改为 Compose [SourceLoginDialog]
 * 内的 HeaderDialog。断言语义不变：
 * - 登录头为空时回退展示空文案，而不是只挂标题的空弹窗；
 * - 登录头非空时展示内容并保留复制动作。
 *
 * [HttpTtsEditDialog] 属其他域，仍为旧 alert 实现，沿用旧抽取口径，不动其断言。
 */
class LoginHeaderDialogContractTest {

    @Test
    fun `login header dialogs render empty content instead of a title only dialog`() {
        val sourceLogin = readProjectFile(
            "src/main/java/io/legado/app/ui/login/SourceLoginDialog.kt"
        )
        val httpTts = readProjectFile(
            "src/main/java/io/legado/app/ui/book/read/config/HttpTtsEditDialog.kt"
        )

        val sourceLoginAction = composeHeaderAction(sourceLogin)
        val httpTtsAction = oldLoginHeaderAction(httpTts)

        // 空头回退：两处都必须保留「去空白判空 + 空文案兜底」。
        assertEmptyHeaderFallback(sourceLoginAction, expectEmptyMessage = "?: getString(R.string.empty)")
        assertEmptyHeaderFallback(httpTtsAction, expectEmptyMessage = "?: setMessage(R.string.empty)")

        // Compose 落点：非空头分支保留复制动作，且复制前判空。
        assertTrue(sourceLoginAction.contains("takeIf { it.isNotBlank() }"))
        assertTrue(sourceLoginAction.contains("header?.let { appCtx.sendToClip(it) }"))
        assertTrue(sourceLoginAction.contains("getString(R.string.copy_text)"))
    }

    /** 旧 alert 菜单分支抽取（HttpTtsEditDialog 沿用）。 */
    private fun oldLoginHeaderAction(source: String): String =
        source.substringAfter(
            "R.id.menu_show_login_header -> alert {",
            missingDelimiterValue = "",
        ).substringBefore(
            "R.id.menu_del_login_header",
            missingDelimiterValue = "",
        )

    /** Compose 落点：抽取 `HeaderDialog` 组合函数体。 */
    private fun composeHeaderAction(source: String): String =
        source.substringAfter("private fun HeaderDialog()", missingDelimiterValue = "")
            .substringBefore("\n    private fun ", missingDelimiterValue = "")

    private fun assertEmptyHeaderFallback(action: String, expectEmptyMessage: String) {
        assertTrue(action.isNotEmpty())
        assertTrue(action.contains("takeIf { it.isNotBlank() }"))
        assertTrue(action.contains(expectEmptyMessage))
    }

    private fun readProjectFile(pathInApp: String): String {
        val file = sequenceOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull(File::isFile)
        requireNotNull(file) { "Project file not found: $pathInApp" }
        return file.readText()
    }
}
