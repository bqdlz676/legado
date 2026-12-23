package io.legado.app.ui.card

import io.legado.app.ui.components.contract.ComponentVisualState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * B18 六态收敛 · legacy 空态卡状态映射与 0.35 裁决断言（纯 JVM）。
 *
 * 覆盖锚点卡判据 4（自持状态收敛到契约六态，不立第二套「能不能点」）与
 * 判据 5（离线局部 0.35 压淡与契约 OFFLINE=1f 冲突，裁决：契约单源，0.35 移除）。
 *
 * 说明：EmptyStateCard.kt 含 Compose 注解，单测不直接加载其 Composable；映射口径以
 * 源码条款 + 契约枚举值双侧断言回证，避免在 JVM 单测里拉起 Compose 运行时。
 */
class B18EmptyCardStateTest {

    private val emptyCardSource: String by lazy {
        File(sourceRoot, "io/legado/app/ui/card/EmptyStateCard.kt").readText().lines()
            .filterNot { it.trimStart().startsWith("*") || it.trimStart().startsWith("//") }
            .joinToString("\n")
    }

    // ─────────────────────────── 判据 4：自持状态映射统一六态 ───────────────────────────

    @Test
    fun `空态卡映射覆盖 禁用 离线 空 加载 四档`() {
        val clauses = emptyCardSource.lines().filter { it.startsWith("    ") }
        assertTrue("Disabled 档必须映射契约 DISABLED",
            clauses.any { it.contains("CardState.Disabled") && it.contains("DISABLED") })
        assertTrue("Offline 变体必须映射契约 OFFLINE",
            clauses.any { it.contains("EmptyKind.Offline") && it.contains("OFFLINE") })
        assertTrue("NotFound 变体必须映射契约 EMPTY",
            clauses.any { it.contains("EmptyKind.NotFound") && it.contains("EMPTY") })
        assertTrue("Loading 档必须映射契约 LOADING",
            clauses.any { it.contains("CardState.Loading") && it.contains("LOADING") })
    }

    @Test
    fun `行动按钮走墨触闸 许可来自契约 eventsAllowed`() {
        assertTrue("按钮必须经 rememberInkGesture 绑手势",
            emptyCardSource.contains("rememberInkGesture("))
        assertTrue("按钮必须读契约 eventsAllowed 作为许可",
            emptyCardSource.contains("visual.eventsAllowed"))
        val codeLines = emptyCardSource.lines()
            .filter { !isCommentLine(it) }
            .map { it.substringBefore("//") }
        assertFalse("按钮不得保留裸 clickable",
            codeLines.any { it.contains(".clickable(") })
    }

    @Test
    fun `行动按钮经分闸函数裁决 离线独立入口不被硬闸短路`() {
        // B17 分闸：硬闸（禁用 / 加载）与契约 OFFLINE 禁点分开；行动按钮许可必须经 resolveEventsAllowed
        // 裁决，standaloneInteractive 离线重试入口在未禁用、未加载时放行自身点击。
        assertTrue("行动按钮必须经 resolveEventsAllowed 裁决分闸",
            emptyCardSource.contains("resolveEventsAllowed("))
        val codeLines = emptyCardSource.lines()
            .filter { !isCommentLine(it) }
            .map { it.substringBefore("//") }
        assertFalse("行动按钮不得把契约离线闸喂成硬闸 enabled=visual.eventsAllowed",
            codeLines.any { it.contains("enabled = visual.eventsAllowed") })
    }

    @Test
    fun `卡片内不存在第二套独立可点布尔`() {
        // 除契约映射产出的 visual.eventsAllowed 外，不允许再出现 enabled/isClickable 之类自持开关
        val codeLines = emptyCardSource.lines()
            .filter { !isCommentLine(it) }
            .map { it.substringBefore("//") }
        assertFalse(
            "空态卡不得另立 isClickable / interactive 布尔",
            codeLines.any { Regex("isClickable|interactive\\s*=").containsMatchIn(it) },
        )
    }

    // ─────────────────────────── B28 预留组件公共面锁 ───────────────────────────

    @Test
    fun `B28 预留公共面完整 三变体复用基座 待 S-09 S-10 宿主接线`() {
        // B28 判定 A（保留·规格预留）：本组件 main 生产源码零调用，预定宿主为 S-09 阅读空章、
        // S-10 书架空/离线空架（切片-25:50-53；立项-补条款-B档:379）。此断言锁住预留公共面，
        // 防止预留期被误删或改面而 CI 静默漏网；纯 JVM 反射核验，不拉起 Compose 运行时。

        // 第一道 · 编译期符号锁：在编译产物里反射核验真实类与枚举常量存在。
        // 包移动、类改名、内部掏空而名字串原样保留都会在此暴露，不再只匹配源码子串。
        val kindClass = Class.forName("io.legado.app.ui.card.EmptyKind")
        assertTrue("EmptyKind 必须是编译产物中的枚举类", kindClass.isEnum)
        // Class<*> 的 enumConstants 是 Array<out Any>，元素需按 Enum<*> 取 name，否则类型推断失败
        val constantNames = kindClass.enumConstants?.map { (it as Enum<*>).name }.orEmpty().toSet()
        assertTrue(
            "EmptyKind 必须保留 EmptyShelf NotFound Offline 三变体",
            constantNames == setOf("EmptyShelf", "NotFound", "Offline"),
        )
        // 文件门面类承载顶层六态映射纯函数；门面缺失即组件被移包或整面改撤。
        Class.forName("io.legado.app.ui.card.EmptyStateCardKt")

        // 第二道 · 粗粒度文本兜底锁：两道锁并存的适用条件——符号锁为主，验证产物里的真实
        // 符号；文本锁为辅，只在源码文件整删、路径断裂时给出可读的源码级红，并兜住符号锁
        // 未覆盖的基座调用字样，文本锁不单独作为公共面存在的依据。
        assertTrue(
            "空态卡源码兜底须保留三变体与映射纯函数字样",
            emptyCardSource.contains("EmptyKind.EmptyShelf") &&
                emptyCardSource.contains("EmptyKind.NotFound") &&
                emptyCardSource.contains("EmptyKind.Offline") &&
                emptyCardSource.contains("fun emptyCardVisualState("),
        )
        assertTrue("空态卡必须复用 CardBase 卡片基座",
            emptyCardSource.contains("CardBase("))
    }

    // ─────────────────────────── 判据 5：0.35 裁决 ───────────────────────────

    @Test
    fun `离线局部三零点三五压淡已移除 代码行无残留`() {
        val codeLines = emptyCardSource.lines()
            .filter { !isCommentLine(it) }
            .map { it.substringBefore("//") }
        assertFalse("离线文字 / 断环不得再 copy(alpha = 0.35f)",
            codeLines.any { it.contains("0.35f") })
    }

    @Test
    fun `契约离线档保持 1f 不压淡 事件仍禁点 枚举语义未改`() {
        assertEquals(1f, ComponentVisualState.OFFLINE.contentAlpha, 1e-6f)
        assertFalse(ComponentVisualState.OFFLINE.eventsAllowed)
        assertEquals(1f, ComponentVisualState.EMPTY.contentAlpha, 1e-6f)
        assertTrue(ComponentVisualState.EMPTY.eventsAllowed)
    }

    // ─────────────────────────── 推荐词点选槽（SEARCH-HOT-PICK） ───────────────────────────

    @Test
    fun `空态卡签名含推荐词点选回调槽`() {
        assertTrue(
            "签名必须声明末位可空 onPickRecommendation",
            emptyCardSource.contains("onPickRecommendation: ((String) -> Unit)? = null"),
        )
    }

    @Test
    fun `推荐词渲染处接线点选回调并回传词名`() {
        assertTrue(
            "推荐词行必须经既有墨触闸 rememberInkGesture 绑手势",
            emptyCardSource.contains("rememberInkGesture("),
        )
        assertTrue(
            "推荐词点击必须回传对应词名 title",
            emptyCardSource.contains("pickRecommendation?.invoke(title)"),
        )
    }

    @Test
    fun `搜索空态档把推荐词回调接到既有历史点选`() {
        val hostSource = File(
            sourceRoot,
            "io/legado/app/ui/main/search/SearchPageScreen.kt",
        ).readText()
        assertTrue(
            "Empty 档 EmptyStateCard 必须传 onPickRecommendation = onPickHistory",
            hostSource.contains("onPickRecommendation = onPickHistory"),
        )
    }

    private fun isCommentLine(line: String): Boolean {
        val trimmed = line.trim()
        return trimmed.startsWith("*") || trimmed.startsWith("//") || trimmed.startsWith("/*")
    }

    private val sourceRoot: File by lazy {
        sequenceOf(File("src/main/java"), File("app/src/main/java"))
            .first { it.isDirectory }
    }
}
