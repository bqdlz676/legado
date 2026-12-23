package io.legado.app.ui2.icons

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 切片-24 功能图标全集 · 纯 JVM 守卫对账（只用 org.junit + java.*，不依赖 Android / Compose / 资源编译）。
 *
 * 口径锚点：docs/落文-规格切片/切片-24-功能图标全集.md
 *  - 抽取所有反引号包裹的 `ic_*.xml` 声明名；PNG（ic_launcher.png / ic_launcher_small.png）
 *    不参与 Vector 统计：前者属品牌资产另案，后者 F-46 墨印作废。
 *  - 实体槽：app/src/main/res/drawable/<name>.xml；别名槽：values/drawables.xml 的
 *    <item name="ic_..." type="drawable">@drawable/...（ic_sim_bgm→ic_music，
 *    ic_sim_layers→ic_paint_layers，与切片-24 第 79/80 行同源）。
 *
 * 规格留裁（R10）：切片散文称“77 个 VectorDrawable”，实测 xml 声明名为 75（73 实体 +
 * 2 别名槽），差额为散文口径措辞，不在本守卫内裁断；若切片改数，需同步改 EXPECTED_XML_NAMES。
 */
class IconUnionAuditTest {

    private companion object {
        // 实测钉死：切片-24 全文抽取到的唯一 `ic_*.xml` 名数量（来源：b12070de 基线对账）。
        const val EXPECTED_XML_NAMES = 75

        // 别名槽 → 实体文件名（切片-24 第 79/80 行）。
        val ALIAS_TARGETS = mapOf(
            "ic_sim_bgm" to "ic_music",
            "ic_sim_layers" to "ic_paint_layers",
        )
    }

    private val repoRoot: File by lazy { locateRepoRoot() }

    private val sliceFile: File by lazy {
        File(repoRoot, "docs/落文-规格切片/切片-24-功能图标全集.md")
    }

    private val drawableDir: File by lazy {
        File(repoRoot, "app/src/main/res/drawable")
    }

    private val aliasFile: File by lazy {
        File(repoRoot, "app/src/main/res/values/drawables.xml")
    }

    /** 从切片全文抽取唯一 `ic_*.xml` 声明名（保序去重，返回不带扩展名的基名）。 */
    private fun sliceXmlNames(): Set<String> {
        val text = sliceFile.readText(Charsets.UTF_8)
        val regex = Regex("`(ic_[a-z0-9_]+\\.xml)`")
        return LinkedHashSet(
            regex.findAll(text).map { it.groupValues[1].removeSuffix(".xml") }.toList(),
        )
    }

    /** drawables.xml 别名：别名槽名 → 实体 drawable 基名。 */
    private fun aliasMap(): Map<String, String> {
        val text = aliasFile.readText(Charsets.UTF_8)
        val regex = Regex("""name="(ic_[a-z0-9_]+)" type="drawable">@drawable/(ic_[a-z0-9_]+)""")
        return regex.findAll(text).associate { it.groupValues[1] to it.groupValues[2] }
    }

    /** drawable 目录下实体 ic_*.xml 基名集合。 */
    private fun diskDrawableNames(): Set<String> {
        val dir = drawableDir
        assertTrue("drawable 目录不存在: $dir", dir.isDirectory)
        return dir.listFiles { f ->
                f.isFile && f.name.startsWith("ic_") && f.name.endsWith(".xml")
            }
            .orEmpty()
            .map { it.name.removeSuffix(".xml") }
            .toSet()
    }

    @Test
    fun `slice xml name count matches pinned baseline`() {
        assertEquals(
            "切片-24 抽取的 xml 声明名数量与钉死基线不符；若切片扩编需同步改 EXPECTED_XML_NAMES",
            EXPECTED_XML_NAMES,
            sliceXmlNames().size,
        )
    }

    @Test
    fun `every slice icon resolves to a drawable file or alias slot`() {
        val disk = diskDrawableNames()
        val aliases = aliasMap()
        val unresolved = sliceXmlNames().filter { name -> name !in disk && name !in aliases }
        assertTrue(
            "切片-24 存在未落地图标: $unresolved",
            unresolved.isEmpty(),
        )
    }

    @Test
    fun `alias slots point to existing entity icons`() {
        val disk = diskDrawableNames()
        val aliases = aliasMap()
        ALIAS_TARGETS.forEach { (alias, target) ->
            assertTrue("别名槽缺失: $alias", alias in aliases)
            assertEquals("别名 $alias 指向实体不符", target, aliases[alias])
            assertTrue("别名实体文件缺失: $target", target in disk)
        }
    }

    @Test
    fun `no dasharray in any disk ic drawable`() {
        // VectorDrawable 不支持 strokeDasharray（前单踩过），虚线须用多段短实线手工拼。
        val offenders = diskDrawableNames()
            .map { File(drawableDir, "$it.xml") }
            .filter { it.readText(Charsets.UTF_8).contains("strokeDasharray") }
            .map { it.name }
        assertTrue("存在 strokeDasharray 违禁图标: $offenders", offenders.isEmpty())
    }

    @Test
    fun `no legacy ic nav naming survives`() {
        // 切片-24 验收判据 1：旧猜测名 ic_nav_* 一律 0 存在。
        val nav = diskDrawableNames().filter { it.startsWith("ic_nav_") }
        assertTrue("残留旧命名 ic_nav_*: $nav", nav.isEmpty())
    }

    /**
     * 向上找仓库根：起点为当前工作目录 canonicalFile（防 Gradle cwd=app/ 导致相对路径 FNF），
     * 命中标记 app/src/main/res/values/drawables.xml 即止；兜底双候选 "." / "app"。
     */
    private fun locateRepoRoot(): File {
        var cur = File(".").canonicalFile
        val marker = "app/src/main/res/values/drawables.xml"
        while (true) {
            if (File(cur, marker).isFile) return cur
            val parent = cur.parentFile ?: break
            cur = parent
        }
        return sequenceOf(File("."), File("app"))
            .first { File(it, marker).isFile }
            .canonicalFile
    }
}
