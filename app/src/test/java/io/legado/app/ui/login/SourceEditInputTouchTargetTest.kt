package io.legado.app.ui.login

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * C8 迁移后静态契约：登录表单由旧 `ItemSourceEditBinding` + `TextInputLayout`
 * 改为共享 Compose 输入件 [io.legado.app.ui.components.ToolTextField]。断言语义不变：
 * - 登录表单复用共享输入件，不另造第二套输入；
 * - 旧版与 v2 密码字段都暴露可见性切换。
 */
class SourceEditInputTouchTargetTest {

    @Test
    fun `shared source editor input has an accessible touch target`() {
        val layout = readProjectFile("src/main/res/layout/item_source_edit.xml")

        assertTrue(layout.contains("android:minHeight=\"48dp\""))
        assertTrue(layout.contains("android:paddingHorizontal=\"12dp\""))
        assertTrue(layout.contains("android:paddingTop=\"12dp\""))
        assertTrue(layout.contains("android:paddingBottom=\"12dp\""))
        assertFalse(layout.contains("TouchTargetSizeCheck"))
    }

    @Test
    fun `login form reuses the shared source editor input`() {
        val source = readProjectFile(
            "src/main/java/io/legado/app/ui/login/SourceLoginDialog.kt"
        )

        assertTrue(source.contains("ToolTextField("))
    }

    @Test
    fun `legacy and v2 password fields expose visibility toggles`() {
        val dialog = readProjectFile(
            "src/main/java/io/legado/app/ui/login/SourceLoginDialog.kt"
        )

        // 旧版（v1）密码行按行名切换可见态。
        assertTrue(dialog.contains("passwordVisible[name] = !visible"))
        // v2 密码行按字段 key 切换可见态。
        assertTrue(dialog.contains("passwordVisible[key] = !visible"))
    }

    private fun readProjectFile(pathInApp: String): String {
        val file = sequenceOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull(File::isFile)
        requireNotNull(file) { "Project file not found: $pathInApp" }
        return file.readText()
    }
}
