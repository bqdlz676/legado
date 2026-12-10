package io.legado.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * R14 关 3D（[AppConfig.no3D]）卡片接线源码契约：
 *
 * - 6 个卡片 / 动效件均读取 `AppConfig.no3D`，关闭分支存在；
 * - 关闭分支下：透视倾角归零（rotationX / rotationY），旧 View 件不设 cameraDistance，
 *   Compose 件不进入倾角动画。
 *
 * 本类为源码文本契约测试：只读 .kt 原文做 `contains` 断言，不实例化 Android 组件，
 * 不跑编译、不触 gradle / CI。断言不绑定具体行号。
 *
 * 依赖说明：`ui/card/BookCard.kt`、`ui/card/ClassicCard.kt`、
 * `ui/main/bookshelf/ShelfBookCard.kt`、`ui/main/explore/InkExploreMotion.kt`
 * 四个文件由另一并行槽位落地；在它们改完之前，对应用例的 no3D / 归零断言会失败，
 * 属正常依赖关系。
 */
class No3DCardWiringContractTest {

    @Test
    fun `bookCard reads no3D and zeroes rotationX when closed`() {
        val source = readProjectFile("src/main/java/io/legado/app/ui/card/BookCard.kt")

        // 确实读取了关 3D 偏好
        assertTrue(source.contains("AppConfig.no3D"))
        assertTrue(source.contains("threeDDisabled"))
        // 关闭分支：俯仰目标角恒 0，rotationX 走归零后的倾角值
        assertTrue(source.contains("if (threeDDisabled) 0f"))
        assertTrue(source.contains("rotationX = tilt"))
        // 关闭时不配透视相机距离
        assertTrue(source.contains("if (!threeDDisabled) cameraDistance"))
    }

    @Test
    fun `classicCard reads no3D and zeroes rotationX when closed`() {
        val source = readProjectFile("src/main/java/io/legado/app/ui/card/ClassicCard.kt")

        assertTrue(source.contains("AppConfig.no3D"))
        assertTrue(source.contains("threeDDisabled"))
        // 关闭分支：仅 Hover 起倾角的规则被关闭态短路，目标角恒 0
        assertTrue(source.contains("if (threeDDisabled || state != CardState.Hover) 0f else 3f"))
        assertTrue(source.contains("rotationX = tilt"))
        assertTrue(source.contains("if (!threeDDisabled) cameraDistance"))
    }

    @Test
    fun `shelfBookCard reads no3D and zeroes rotationX and rotationY when closed`() {
        val source = readProjectFile("src/main/java/io/legado/app/ui/main/bookshelf/ShelfBookCard.kt")

        assertTrue(source.contains("AppConfig.no3D"))
        assertTrue(source.contains("threeDDisabled"))
        // 关闭分支：X / Y 两轴目标角均恒 0
        assertTrue(source.contains("else 0f"))
        assertTrue(source.contains("if (threeDDisabled) 0f"))
        assertTrue(source.contains("rotationX = tiltX"))
        assertTrue(source.contains("rotationY = tiltY"))
        assertTrue(source.contains("if (!threeDDisabled) cameraDistance"))
    }

    @Test
    fun `inkExploreMotion reads no3D and skips tilt animation when closed`() {
        val source = readProjectFile("src/main/java/io/legado/app/ui/main/explore/InkExploreMotion.kt")

        assertTrue(source.contains("AppConfig.no3D"))
        assertTrue(source.contains("threeDDisabled"))
        // 关闭分支：绕 Y 轴倾角目标恒 0，不进入倾角动画
        assertTrue(source.contains("if (threeDDisabled) 0f"))
        assertTrue(source.contains("this.rotationY = rotationY"))
        assertTrue(source.contains("if (!threeDDisabled) cameraDistance"))
    }

    @Test
    fun `inkCardMotion reads no3D and skips cameraDistance when closed`() {
        val source = readProjectFile("src/main/java/io/legado/app/ui/widget/InkCardMotion.kt")

        assertTrue(source.contains("AppConfig.no3D"))
        assertTrue(source.contains("threeDDisabled"))
        // 关闭分支：不设 cameraDistance、不跑 rotationY 前倾（早退改为条件分支，保住 2D 缩放）
        assertTrue(source.contains("if (!disabled)"))
        assertTrue(source.contains("if (!disabled) rotationY(4.5f)"))
        assertTrue(source.contains("cameraDistance = 9600f * view.resources.displayMetrics.density"))
        // 按压缩放属平面手感，关 3D 不得连它一起关掉
        assertTrue(source.contains("scaleX(0.985f)"))
    }

    @Test
    fun `exploreInkFragment reads no3D and rotationY has no effect when closed`() {
        val source = readProjectFile("src/main/java/io/legado/app/ui/main/explore/ExploreInkFragment.kt")

        assertTrue(source.contains("AppConfig.no3D"))
        assertTrue(source.contains("threeDDisabled"))
        // 关闭分支：rotationY 归 0，不配透视相机距离
        assertTrue(source.contains("rotationY = 0f"))
        assertTrue(source.contains("cameraDistance = 9600f * resources.displayMetrics.density"))
    }

    private fun readProjectFile(pathInApp: String): String {
        val file = sequenceOf(File(pathInApp), File("app/$pathInApp"))
            .firstOrNull(File::isFile)
        requireNotNull(file) { "Project file not found: $pathInApp" }
        return file.readText()
    }
}
