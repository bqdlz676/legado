package io.legado.app.ui.login

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 旧 `item_source_edit.xml` 退役后的行件钉住测试。
 *
 * 旧→新对照（旧 XML / 旧 binding 断言 → 新 Compose 行件断言）：
 *  - minHeight=48dp / paddingHorizontal=12dp / paddingTop=12dp / paddingBottom=12dp
 *    → `DialogTextField` 行件的 12dp 水平内边距 + 6dp 行间距；触控目标不再由 XML minHeight 兜底
 *  - 旧 XML 的 lint 豁免标记不出现 → 行件源码不引用旧 `TouchTargetSizeCheck`
 *  - `SourceLoginDialog` 含 `ItemSourceEditBinding.inflate(` → 四个宿主均挂 `DialogTextField`，且零 binding 引用
 *  - legacy / v2 `END_ICON_PASSWORD_TOGGLE` → 两侧密码行均用 `PasswordVisualTransformation` + `PasswordToggle`
 */
class SourceEditInputTouchTargetTest {

    @Test
    fun `shared source editor row is the Compose DialogTextField`() {
        val scaffold = readProjectFile(
            "src/main/java/io/legado/app/ui/components/dialog/DialogScaffold.kt"
        )

        assertTrue(scaffold.contains("fun DialogTextField("))
        assertTrue(scaffold.contains("padding(horizontal = 12.dp, vertical = 10.dp)"))
        assertTrue(scaffold.contains("Arrangement.spacedBy(6.dp)"))
        assertTrue(scaffold.contains("readOnly: Boolean = false"))
        assertTrue(scaffold.contains("onClick: (() -> Unit)? = null"))
        assertFalse(scaffold.contains("TouchTargetSizeCheck"))
    }

    @Test
    fun `login and rss hosts migrated off the old source edit binding`() {
        val legacy = readProjectFile("src/main/java/io/legado/app/ui/login/SourceLoginDialog.kt")
        val v2 = readProjectFile("src/main/java/io/legado/app/ui/login/SourceLoginV2Delegate.kt")
        val remote = readProjectFile("src/main/java/io/legado/app/ui/book/import/remote/ServerConfigDialog.kt")
        val rss = readProjectFile("src/main/java/io/legado/app/ui/rss/source/edit/RssSourceEditAdapter.kt")

        assertTrue(legacy.contains("DialogTextField"))
        assertTrue(v2.contains("DialogTextField"))
        assertTrue(remote.contains("DialogTextField"))
        assertTrue(rss.contains("DialogTextField"))

        assertFalse(legacy.contains("ItemSourceEditBinding.inflate("))
        assertFalse(v2.contains("ItemSourceEditBinding.inflate("))
        assertFalse(remote.contains("ItemSourceEditBinding.inflate("))
        assertFalse(rss.contains("ItemSourceEditBinding.inflate("))
    }

    @Test
    fun `password fields keep visibility toggles in legacy and v2`() {
        val legacy = readProjectFile("src/main/java/io/legado/app/ui/login/SourceLoginDialog.kt")
        val v2 = readProjectFile("src/main/java/io/legado/app/ui/login/SourceLoginV2Delegate.kt")

        assertTrue(legacy.contains("PasswordVisualTransformation"))
        assertTrue(legacy.contains("PasswordToggle"))
        assertTrue(v2.contains("PasswordVisualTransformation"))
        assertTrue(v2.contains("PasswordToggle"))
        assertFalse(legacy.contains("END_ICON_PASSWORD_TOGGLE"))
        assertFalse(v2.contains("END_ICON_PASSWORD_TOGGLE"))
    }

    private fun readProjectFile(pathInApp: String): String {
        val file = sequenceOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull(File::isFile)
        requireNotNull(file) { "Project file not found: $pathInApp" }
        return file.readText()
    }
}
