package io.legado.app.audio

import io.legado.app.help.audio.bgm.BgmController
import io.legado.app.help.audio.bgm.BgmDuckable
import io.legado.app.help.audio.bgm.BgmPhase
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.lang.reflect.Modifier

/**
 * D27 / D26 音频防回归守卫（纯 JVM，不触达 Android 硬件 / Context / 真实解码）。
 *
 * 把守三组规格契约：
 * ① 音效包体积上限与旧轨清理（切片-23:32/:78 全 App 音效包 < 2MB；:52 至 :63 旧 R.raw.ink_* 槽位已移除）；
 * ② 短音效池全局单例形态与生产树唯一池口（切片-23:44 全局 SoundPool 单例；:79 唯一 SoundPool 实例）；
 * ③ BGM ducking 系数与渐变窗（切片-22:27/:61/:77 音效帧 BGM ≤0.3，下压 ≤500ms、恢复 ≤800ms）。
 *
 * 不重复造既有断言：12 可播 + 2 无声 = 14 行、wav 落档存在性、静音项不挂资产、
 * maxStreams=4、六阶段枚举 / 五段资产计数，分别由
 * `SfxAssetRegistryTest` / `SfxAssetLandedTest` / `InkSoundPoolTest` / `BgmControllerTest` 守，
 * 本文件只补它们没覆盖的体积、单例形态、ducking 三条线。
 */
class AudioGuardTest {

    /** 规格上限：全 App 音效包 < 2MB（切片-23:32「全 App 音效包 < 2MB」；:78 验收判据 3 总体积 <2MB）。 */
    private val twoMb = 2L * 1024L * 1024L

    @After
    fun tearDown() {
        InkSoundPool.resetForTest()
        BgmController.resetForTest()
    }

    // ---- ① 体积上限 / 旧轨清理 ----

    @Test
    fun `assets_sfx 全部 wav 总体积在 2MB 规格上限内`() {
        val sfxDir = File(repositoryRoot(), "app/src/main/assets/sfx")
        assertTrue("sfx 资产目录必须可读: ${sfxDir.absolutePath}", sfxDir.isDirectory)

        val wavs = sfxDir.listFiles { f -> f.isFile && f.name.endsWith(".wav") }.orEmpty()
        val totalBytes = wavs.sumOf { it.length() }

        // 切片-23:32 与 :78：音效包总体积 < 2MB；上限按字节 2×1024×1024 计。
        assertTrue(
            "音效包总体积 ${totalBytes} B 须 < 2MB（$twoMb B），现存 ${wavs.size} 段 wav",
            totalBytes < twoMb,
        )
    }

    @Test
    fun `assets_sfx 目录内无 ink_ 前缀 ogg 旧休眠轨`() {
        val sfxDir = File(repositoryRoot(), "app/src/main/assets/sfx")
        assertTrue("sfx 资产目录必须可读: ${sfxDir.absolutePath}", sfxDir.isDirectory)

        // 切片-23:52 至 :63 骨架旧挂的 R.raw.ink_* 槽位名已随单轨收口移除；sfx 活轨只允许 wav，
        // 谁把 ink_*.ogg 加回 assets/sfx，这里直接红。
        val staleOgg = sfxDir.listFiles { f ->
            f.isFile && f.name.startsWith("ink_") && f.name.endsWith(".ogg")
        }.orEmpty()
        assertEquals("assets/sfx 内不得残留 ink_*.ogg 旧休眠轨", emptyList<File>(), staleOgg.toList())
    }

    // ---- ② 单例形态 / 唯一池口 ----

    @Test
    fun `InkSoundPool 是 Kotlin object 单例，静态 INSTANCE 恒等`() {
        assertIsKotlinSingleton(InkSoundPool)
    }

    @Test
    fun `AndroidInkSoundPoolFactory 是 Kotlin object 单例，静态 INSTANCE 恒等`() {
        assertIsKotlinSingleton(AndroidInkSoundPoolFactory)
    }

    @Test
    fun `生产树 SoundPool Builder 仅一处，短音效池全局唯一`() {
        val root = repositoryRoot()
        val srcRoot = File(root, "app/src/main/java")
        assertTrue("生产源码目录必须可读: ${srcRoot.absolutePath}", srcRoot.isDirectory)

        // 切片-23:79：InkSoundPool 是唯一 SoundPool 实例；Builder 计数 =1 或 =2（D26 BGM 一个须注释区分）。
        // 实现口径：BGM 走 RealBgmPool 的 MediaPlayer 单轨，不建 SoundPool，故生产树 Builder 应 =1，
        // 且唯一一处归短音效生产适配器 AndroidInkSoundPoolFactory。
        val builderFiles = mutableListOf<File>()
        srcRoot.walkTopDown()
            .filter { it.isFile && it.name.endsWith(".kt") }
            .forEach { file ->
                val hitsBuilder = file.readText().lineSequence().any { it.contains("SoundPool.Builder()") }
                if (hitsBuilder) builderFiles += file
            }

        assertEquals("生产树 SoundPool.Builder 必须仅一处", 1, builderFiles.size)
        assertEquals(
            "唯一 Builder 必须归短音效生产适配器",
            "AndroidInkSoundPoolFactory.kt",
            builderFiles.first().name,
        )
    }

    // ---- ③ BGM ducking ----

    @Test
    fun `duckBgm 把 BGM 压到规格 0_3 系数，且系数落在 0 到 0_3 之间`() {
        val pool = DuckSpyPool()
        BgmController.bindPool(pool)

        BgmController.duckBgm()

        // 切片-22:27「配乐在那个瞬间自动降音量到 30%」；:61「鼓点音量降到 0.3」；
        // :77「音效帧 BGM 音量 ≤0.3」。捕获桩池收到的下压系数，钉死 0.3f 且不为负 / 不越满档。
        assertNotNull("duck 必须触达实现 BgmDuckable 的桩池", pool.duckScale)
        val scale = pool.duckScale!!
        assertTrue("duck 系数必须 > 0: $scale", scale > 0f)
        assertTrue("duck 系数必须 ≤ 0.3: $scale", scale <= 0.3f)
        assertEquals(0.3f, scale, 1e-6f)
    }

    @Test
    fun `下压与恢复渐变窗钉死规格上限 500ms 与 800ms`() {
        // 切片-22:77：「0.3 倍时间窗 ≤500ms，恢复 ≤800ms」。控制器持有的渐变窗常量即配置口径，
        // 钉死 500 / 800，防止被随手调大越过规格窗。
        assertEquals("duck 下压渐变窗必须为 500ms", 500, BgmController.DUCK_DOWN_MS)
        assertEquals("duck 恢复渐变窗必须为 800ms", 800, BgmController.RESTORE_UP_MS)
    }

    @Test
    fun `restoreBgm 回调桩池 restore；未实现 duck 口的普通池静默跳过不崩`() {
        val duckable = DuckSpyPool()
        BgmController.bindPool(duckable)
        BgmController.restoreBgm()
        assertEquals("duckable 池必须收到一次 restore", 1, duckable.restoreCalls)

        val plain = PlainSpyPool()
        BgmController.bindPool(plain)
        // 切片-22:77 恢复口径；普通池未实现 BgmDuckable 时控制器静默降级，不抛异常、不触达 play。
        BgmController.duckBgm()
        BgmController.restoreBgm()
        assertEquals("普通池 play 不得被 ducking 路径触发", 0, plain.playCalls)
    }

    // ---- 桩口与工具 ----

    /** 实现 duck 口的桩池：记录下压系数与 restore 次数，不发声。 */
    private class DuckSpyPool : BgmController.BgmPool, BgmDuckable {
        var duckScale: Float? = null
        var restoreCalls = 0

        override fun play(assetKey: String, phase: BgmPhase) = Unit

        override fun duck(scale: Float) {
            duckScale = scale
        }

        override fun restore() {
            restoreCalls++
        }
    }

    /** 普通桩池：只实现 BgmPool，不实现 duck / stop / refresh 口，验证静默跳过分支。 */
    private class PlainSpyPool : BgmController.BgmPool {
        var playCalls = 0

        override fun play(assetKey: String, phase: BgmPhase) {
            playCalls++
        }
    }

    /** 反射断言：Kotlin `object` 编译为带 `static final INSTANCE` 字段的单例，且取值与引用恒等。 */
    private fun assertIsKotlinSingleton(instance: Any) {
        val clazz = instance::class.java
        val instanceField = clazz.declaredFields.firstOrNull { it.name == "INSTANCE" }
        assertNotNull("object 单例须暴露静态 INSTANCE 字段: ${clazz.name}", instanceField)
        val field = instanceField!!
        assertTrue("INSTANCE 必须是静态字段: ${clazz.name}", Modifier.isStatic(field.modifiers))
        assertTrue("INSTANCE 必须是终态字段: ${clazz.name}", Modifier.isFinal(field.modifiers))
        field.isAccessible = true
        assertSame("INSTANCE 必须与当前引用恒等: ${clazz.name}", instance, field.get(null))
    }

    /** 从测试工作目录向上走到含 `app/src/main` 的仓库根；与既有 `SfxAssetLandedTest` 同族口径。 */
    private fun repositoryRoot(): File {
        val userDirectory = File(requireNotNull(System.getProperty("user.dir"))).absoluteFile
        return generateSequence(userDirectory) { it.parentFile }
            .first { File(it, "app/src/main").isDirectory }
    }
}
