package io.legado.app.ui2.sourcepage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 书源页暖金透明度单源守卫（纯 JVM，离线；不引 Android / Compose 依赖，只读源码文本）。
 *
 * 〔本件干什么〕钉死 [SourcePageTokens.DISABLED_GOLD_ALPHA] 真值 0.55f，并守两处消费者
 * （行内开关 [SourceRow]、抽屉小开关 [SourceDetailSheet]）必须引用该常量、禁用金处不得再留
 * 内联 0.55f；谁散写第二份同值字面量都会红。
 *
 * 〔本件不干什么〕不编译生产件、不触 Compose 渲染；不改色基色 gold2，只守透明度口径。
 */
class SourcePageTokensGuardTest {

    private val tokensSource = readProjectFile(
        "src/main/java/io/legado/app/ui2/sourcepage/SourcePageTokens.kt"
    )
    private val rowSource = readProjectFile(
        "src/main/java/io/legado/app/ui2/sourcepage/view/SourceRow.kt"
    )
    private val sheetSource = readProjectFile(
        "src/main/java/io/legado/app/ui2/sourcepage/view/SourceDetailSheet.kt"
    )

    @Test
    fun `禁用金透明度常量恒为零点五五`() {
        assertEquals(0.55f, SourcePageTokens.DISABLED_GOLD_ALPHA, 1e-6f)
    }

    @Test
    fun `令牌件登记常量名与原值`() {
        assertTrue(
            "令牌件须登记 const val DISABLED_GOLD_ALPHA",
            tokensSource.contains("const val DISABLED_GOLD_ALPHA: Float = 0.55f"),
        )
    }

    @Test
    fun `行内开关引用常量且无内联零点五五`() {
        assertTrue(
            "行内开关轨道须引用 SourcePageTokens.DISABLED_GOLD_ALPHA",
            rowSource.contains("SourcePageTokens.DISABLED_GOLD_ALPHA"),
        )
        assertFalse(
            "行内开关禁用金处不得再留内联 0.55f",
            rowSource.contains("0.55f"),
        )
    }

    @Test
    fun `抽屉小开关引用常量且无内联零点五五`() {
        assertTrue(
            "抽屉小开关轨道须引用 SourcePageTokens.DISABLED_GOLD_ALPHA",
            sheetSource.contains("SourcePageTokens.DISABLED_GOLD_ALPHA"),
        )
        assertFalse(
            "抽屉小开关禁用金处不得再留内联 0.55f",
            sheetSource.contains("0.55f"),
        )
    }

    private fun readProjectFile(pathInApp: String): String {
        val candidates = listOf(File(pathInApp), File("app/$pathInApp"))
        return candidates.first { it.isFile }.readText()
    }
}
