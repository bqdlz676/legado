package io.legado.app.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 内置精选典籍随包（patch228）守护测试。
 *
 * 守的是什么（对应《完美APK-定义》§4.1「书架首屏非空（内置书随包）」）：
 * - 旧口径 externalizeAssets=true 把 `books` 整个路径分量写进 ignoreAssetsPattern，
 *   release 包 `assets/books/` 0 条目 → 首启书架空白；
 * - 新口径由 `preparePackagedAssets`（Sync）铺打包视图，视图里 `books/` 只留十五部精选典籍。
 *
 * 本测试不跑 Gradle（L3 由云端 CI 判），只守「能静默坏掉的那一层」：
 * 1. build.gradle 里的随包清单与这里期望的十五部一致，且每条都能在源盘上找到、非空；
 * 2. 十五部书在 `_catalog.tsv` 里都有行且状态为「已核」（许可/出处已在册，不夹带未核文本）；
 * 3. 随包总量不超 8 MiB（体积外置方案 A 的余量口径：整树 4.2 GiB，随包只留 5.12 MiB）；
 * 4. build.gradle 不再把 `books` 写成整树忽略，且确实注册了打包视图并挂了 main.assets。
 *    —— 第 4 条守的是「改回去」：谁把 `"books"` 塞回 excludedAssetPatterns，这里直接红。
 *
 * 名单口径来源：前 10 部 = SearchHotResolver.SEED_KEYS 十个离线种子词逐词对应（离线搜到词 → 有书可翻）；
 * 后 5 部 = 吸收并行分支 books_bundled 里本仓没有的五部（详见 build.gradle 同名注释与 36 号裁决）。
 * 改名单必须同时改 build.gradle 与本测试。
 */
class BundledBooksPackagingTest {

    @Test
    fun `bundled book list in build gradle matches the ten curated classics`() {
        val root = repositoryRoot()
        val gradle = File(root, "app/build.gradle").readText(Charsets.UTF_8)
        val declared = parseBundledBooks(gradle)
        assertEquals(
            "build.gradle 的 BUNDLED_BOOKS 与守护测试期望不一致（改名单须两处同改）",
            EXPECTED_BOOKS,
            declared,
        )
    }

    @Test
    fun `every bundled book exists on disk, is non empty and fits the pack budget`() {
        val root = repositoryRoot()
        val booksDir = File(root, "app/src/main/assets/books")
        var total = 0L
        for (name in EXPECTED_BOOKS) {
            val file = File(booksDir, "$name.txt")
            assertTrue("随包典籍缺失：${file.relativeTo(root).invariantSeparatorsPath}", file.isFile)
            assertTrue("随包典籍为空：${name}.txt", file.length() > 0L)
            total += file.length()
        }
        assertTrue(
            "随包典籍总量 ${total / 1024 / 1024} MiB 超 8 MiB 预算：$total B",
            total <= PACK_BUDGET_BYTES,
        )
    }

    @Test
    fun `every bundled book has a verified catalog row`() {
        val root = repositoryRoot()
        val catalog = File(root, "app/src/main/assets/books/_catalog.tsv")
        assertTrue("书目主表缺失：app/src/main/assets/books/_catalog.tsv", catalog.isFile)
        val rows = catalog.readLines(Charsets.UTF_8)
        val header = rows.first().split("\t")
        val fileCol = header.indexOf("file")
        val statusCol = header.indexOf("status")
        assertTrue("_catalog.tsv 缺 file 列：$header", fileCol >= 0)
        assertTrue("_catalog.tsv 缺 status 列：$header", statusCol >= 0)
        val byName = rows.drop(1)
            .map { it.split("\t") }
            .filter { it.size > maxOf(fileCol, statusCol) }
            .associateBy { it[fileCol] }
        for (name in EXPECTED_BOOKS) {
            // 不用非空断言运算符（G8 禁写项）：缺行直接抛 IllegalStateException，测试同样红，静态扫描零命中。
            val row = byName["$name.txt"]
                ?: error("_catalog.tsv 无 $name.txt 行（书目与随包清单不同步）")
            assertEquals(
                "$name.txt 状态不是已核（未核文本不许随包）",
                "已核",
                row[statusCol],
            )
        }
    }

    @Test
    fun `externalize switch keeps books out of ignore pattern and wires packaged view`() {
        val root = repositoryRoot()
        val gradle = File(root, "app/build.gradle").readText(Charsets.UTF_8)
        assertFalse(
            "ignoreAssetsPattern 又把 books 当整树摘掉了：release assets/books/ 会回到 0 条目",
            gradle.contains("""excludedAssetPatterns += ["books", "map", "people"]"""),
        )
        assertTrue(
            "externalizeAssets=true 缺少 map/people 兜底忽略",
            gradle.contains("""excludedAssetPatterns += ["map", "people"]"""),
        )
        assertTrue(
            "缺少 preparePackagedAssets 打包视图任务",
            gradle.contains("tasks.register(\"preparePackagedAssets\""),
        )
        assertTrue(
            "main.assets 没有挂打包视图（externalizeAssets=true 时仍是整树/空树）",
            gradle.contains("android.sourceSets.main.assets.srcDirs = [packagedAssetsFile]"),
        )
    }

    /** 读 build.gradle 里 `def BUNDLED_BOOKS = [ ... ]` 的字符串项，按声明顺序返回。 */
    private fun parseBundledBooks(gradle: String): List<String> {
        val start = gradle.indexOf("def BUNDLED_BOOKS = [")
        assertTrue("build.gradle 里找不到 BUNDLED_BOOKS 声明", start >= 0)
        val body = gradle.substring(start)
        val end = body.indexOf(']')
        assertTrue("BUNDLED_BOOKS 声明没有闭合的 ]", end > 0)
        return Regex("\"([^\"]+)\"")
            .findAll(body.substring(0, end))
            .map { it.groupValues[1] }
            .toList()
    }

    private fun repositoryRoot(): File {
        val userDirectory = File(requireNotNull(System.getProperty("user.dir"))).absoluteFile
        return generateSequence(userDirectory) { it.parentFile }
            .first { File(it, "app/src/main").isDirectory }
    }

    private companion object {
        /** 8 MiB：十五部典籍实测 5,370,944 B，留 3 MiB 余量给版本换底本 / 吸收并集时再加书。 */
        const val PACK_BUDGET_BYTES = 8L * 1024 * 1024

        val EXPECTED_BOOKS = listOf(
            "论语集注",
            "诗经",
            "楚辞补注",
            "庄子集释",
            "春秋左传",
            "孟子",
            "老子道德经王弼注",
            "尔雅",
            "尚书",
            "礼记",
            "世说新语",
            "中庸",
            "古文观止",
            "大学",
            "山海经",
        )
    }
}
