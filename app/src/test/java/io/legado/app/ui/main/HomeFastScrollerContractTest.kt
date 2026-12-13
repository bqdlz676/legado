package io.legado.app.ui.main

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 书架单路 Compose 滚动契约 + 发现页快速滚动偏好开关收口护栏（纯 JVM 静态契约，离线可跑）。
 *
 * 〔搬迁口径〕旧 `ExploreFragment` 是已无挂载的 View 壳（VC 台账 #23），其 FastScroller 挂载 /
 * 摘除 / 滚动条档位旧壳随壳退役；本测试不再解析旧 `fragment_explore.xml`，也不再直读旧 Fragment 源码。
 * 保留两条仍被新面承接的契约：
 *  ① 书架为单路 Compose（InkShelfFragment → BookshelfScreen），旧双路 RecyclerView / FastScroller
 *     类名 / 绑定 / 分路类名零残留；
 *  ② 发现页快速滚动偏好键（`showDiscoveryFastScroller`）在 [AppConfig] 派生默认 false，并在
 *     OtherSection 以 Compose 开关承接；偏好键与设置行不随旧壳删除。
 *
 * 〔缺口〕旧壳 FastScroller 的实际挂载 / 摘除行为在新发现 Compose 屏尚无等价滚动条承接，登记在
 * 接线-TR2 回执，未伪造承接；待 compose-ui-test 接线后在新屏补滚动条护栏。
 */
class HomeFastScrollerContractTest {

    @Test
    fun `bookshelf keeps single-path compose while discovery scroller pref stays wired`() {
        assertBookshelfSinglePathContract()

        val config = projectFile(
            "src/main/java/io/legado/app/help/config/AppConfig.kt",
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        assertTrue(
            config.contains(
                "get() = appCtx.getPrefBoolean(PreferKey.showDiscoveryFastScroller, false)",
            ),
        )

        // 偏好开关已随设置页 Compose 化收口到 OtherSection（旧 pref_config_other.xml 已拆除）：
        // 同一偏好键、默认 false、标题文案不变。
        val otherSection = projectFile(
            "src/main/java/io/legado/app/ui/config/sections/OtherSection.kt",
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        assertTrue(
            otherSection.contains(
                "SwitchRow(PreferKey.showDiscoveryFastScroller, stringRes(R.string.show_discovery_fast_scroller), def = false)",
            ),
        )
    }

    /**
     * 书架已改为单路 Compose（InkShelfFragment → BookshelfScreen），旧 style1/style2
     * 双路 RecyclerView + FastScroller 已拆除。这里做正向（新入口存在且接线）+
     * 负向（旧双路类名 / 绑定 / 滚动条不残留）契约。
     */
    private fun assertBookshelfSinglePathContract() {
        val shelfFragment = projectFile(
            "src/main/java/io/legado/app/ui/main/bookshelf/InkShelfFragment.kt",
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val shelfScreen = projectFile(
            "src/main/java/io/legado/app/ui/main/bookshelf/BookshelfScreen.kt",
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
        val mainActivity = projectFile(
            "src/main/java/io/legado/app/ui/main/MainActivity.kt",
        ).readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")

        // 正向：新单路入口存在，宿主 Fragment 把画面交给 Compose Screen，主界面按单路反射实例化。
        assertTrue(shelfFragment.contains("ComposeView"))
        assertTrue(shelfFragment.contains("BookshelfScreen("))
        assertTrue(shelfScreen.contains("fun BookshelfScreen("))
        // B2：宿主 Activity 已改挂 Compose 主壳 MainShell；书架单路入口仍由 InkShelfFragment →
        // BookshelfScreen 承担，壳内只定挂载位（B3 接线后替换槽位内容）。
        assertTrue(mainActivity.contains("MainShell"))

        // 负向：新书架源码不得残留旧双路 FastScroller / RecyclerView 绑定 / 旧分路类名与旧布局名。
        listOf(shelfFragment, shelfScreen).forEach { source ->
            assertTrue("Residual FastScroller in shelf source", !source.contains("FastScroller"))
            assertTrue("Residual rvBookshelf binding in shelf source", !source.contains("rvBookshelf"))
            assertTrue("Residual style1 split in shelf source", !source.contains("style1"))
            assertTrue("Residual style2 split in shelf source", !source.contains("style2"))
            assertTrue("Residual old adapter in shelf source", !source.contains("BaseBooksAdapter"))
            assertTrue("Residual old fragment in shelf source", !source.contains("BookshelfFragment2"))
            assertTrue(
                "Residual old base fragment in shelf source",
                !source.contains("BaseBookshelfFragment"),
            )
            assertTrue(
                "Residual old shelf layout in shelf source",
                !source.contains("fragment_bookshelf2"),
            )
        }

        // 负向：旧双路 Fragment 源文件已不在源码树（两种工程目录口径都查）。
        val legacyFragment = listOf(
            File("src/main/java/io/legado/app/ui/main/bookshelf/style2/BookshelfFragment2.kt"),
            File("app/src/main/java/io/legado/app/ui/main/bookshelf/style2/BookshelfFragment2.kt"),
        )
        assertFalse("Legacy BookshelfFragment2.kt must be removed", legacyFragment.any { it.isFile })
    }

    private fun projectFile(pathInApp: String): File {
        return listOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull { it.isFile }
            ?: error("Missing project file: $pathInApp")
    }
}
