package io.legado.app.ui.map.globe.host

import io.legado.app.ui.map.globe.GlobeController
import io.legado.app.ui.map.globe.scene.AtmosphereSpec
import io.legado.app.ui.map.globe.scene.CloudSpec
import io.legado.app.ui.map.globe.scene.GlobeScene
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * 大气 / 云层可见性门单测（纯 JVM，不引 Android / Compose）。
 *
 * 覆盖：默认值、toggle 往返、关闭后快照对应字段为关、另一层不受牵连、重开恢复、
 * apply 不改入参、渲染门读快照字段、以及「可见性布尔只存一份」的结构断言。
 * 口径：渲染侧 EarthGlobePass 只读 FrameSnapshot.atmosVisible / cloudVisible；
 * 真源唯一在 MapLayerToggles.states，scene / 门面不存第二份布尔。
 */
class MapLayerVisibilityTest {

    private fun newHost(): GlobeHostController {
        val host = GlobeHostController()
        host.setOnline(false)
        return host
    }

    @Test
    fun `默认大气云层都开，首帧快照两门为真`() {
        val host = newHost()
        val snapshot = host.frame(0.016, System.currentTimeMillis())
        assertTrue(snapshot.atmosVisible)
        assertTrue(snapshot.cloudVisible)
    }

    @Test
    fun `toggle 大气开关往返翻转`() {
        val toggles = MapLayerToggles()
        assertTrue(toggles.isOn(MapLayer.ATMOSPHERE))
        assertFalse(toggles.toggle(MapLayer.ATMOSPHERE))
        assertFalse(toggles.isOn(MapLayer.ATMOSPHERE))
        assertTrue(toggles.toggle(MapLayer.ATMOSPHERE))
        assertTrue(toggles.isOn(MapLayer.ATMOSPHERE))
    }

    @Test
    fun `toggle 云层开关往返翻转`() {
        val toggles = MapLayerToggles()
        assertFalse(toggles.toggle(MapLayer.CLOUD))
        assertTrue(toggles.toggle(MapLayer.CLOUD))
    }

    @Test
    fun `关闭大气后快照 atmosVisible 为关，云层不受影响`() {
        val host = newHost()
        host.layerToggles.setOn(MapLayer.ATMOSPHERE, false)
        val snapshot = host.frame(0.016, System.currentTimeMillis())
        assertFalse(snapshot.atmosVisible)
        assertTrue(snapshot.cloudVisible)
        // 可见性与散射参数分离：规格对象仍在，半径 / 透明度不被开关抹掉，重开逐位恢复。
        assertTrue(snapshot.atmosphere is AtmosphereSpec)
        assertTrue(snapshot.clouds is CloudSpec)
    }

    @Test
    fun `关闭云层后快照 cloudVisible 为关，大气不受影响`() {
        val host = newHost()
        host.layerToggles.setOn(MapLayer.CLOUD, false)
        val snapshot = host.frame(0.016, System.currentTimeMillis())
        assertTrue(snapshot.atmosVisible)
        assertFalse(snapshot.cloudVisible)
    }

    @Test
    fun `重新打开后快照两门恢复真`() {
        val host = newHost()
        host.layerToggles.toggle(MapLayer.ATMOSPHERE)
        host.layerToggles.toggle(MapLayer.CLOUD)
        host.frame(0.016, System.currentTimeMillis())
        host.layerToggles.toggle(MapLayer.ATMOSPHERE)
        host.layerToggles.toggle(MapLayer.CLOUD)
        val snapshot = host.frame(0.016, System.currentTimeMillis())
        assertTrue(snapshot.atmosVisible)
        assertTrue(snapshot.cloudVisible)
    }

    @Test
    fun `apply 投影不改入参快照`() {
        val toggles = MapLayerToggles()
        val host = newHost()
        val before = host.frame(0.016, System.currentTimeMillis())
        assertTrue(before.atmosVisible)
        toggles.setOn(MapLayer.ATMOSPHERE, false)
        val after = toggles.apply(before)
        assertFalse(after.atmosVisible)
        assertTrue(before.atmosVisible) // 快照不可变：入参不被回写
    }

    @Test
    fun `单源结构断言：可见性布尔只存开关一份，scene 门面渲染门各就各位`() {
        // 开关类：唯一可变持有是 states 映射，不另存 Boolean 字段。
        // 只按字段类型钉不变式：Kotlin 编译器会为默认构造参数合成内部字段，不按 declaredFields 总数断言，
        // 避免把合成字段误判成第二份业务状态；映射持有位必须恰好一个，布尔字段必须为零。
        val toggleFields = MapLayerToggles::class.java.declaredFields
        val stateHolders = toggleFields.filter { MutableMap::class.java.isAssignableFrom(it.type) }
        assertEquals(1, stateHolders.size)
        assertFalse(toggleFields.any { isBoolean(it) })

        // scene：只持有规格对象（AtmosphereSpec / CloudSpec），不持有可见性 Boolean。
        val sceneFields = GlobeScene::class.java.declaredFields
        val atmosField = sceneFields.first { it.name == "atmosphere" }
        val cloudField = sceneFields.first { it.name == "clouds" }
        assertEquals(AtmosphereSpec::class.java, atmosField.type)
        assertEquals(CloudSpec::class.java, cloudField.type)
        assertFalse(sceneFields.any { isBoolean(it) && it.name.contains("atmos", true) })
        assertFalse(sceneFields.any { isBoolean(it) && it.name.contains("cloud", true) })

        // 门面：不另存大气 / 云层可见性布尔。
        val controllerFields = GlobeController::class.java.declaredFields
        assertFalse(controllerFields.any { isBoolean(it) && it.name.contains("atmos", true) })
        assertFalse(controllerFields.any { isBoolean(it) && it.name.contains("cloud", true) })

        // 快照：两门是不可变 val，不存在 var 第二份可写状态。
        val snapshotSrc = read("io/legado/app/ui/map/globe/render/FrameSnapshot.kt")
        assertTrue(snapshotSrc.contains("val atmosVisible: Boolean = true"))
        assertTrue(snapshotSrc.contains("val cloudVisible: Boolean = true"))
        assertFalse(snapshotSrc.contains("var atmosVisible"))
        assertFalse(snapshotSrc.contains("var cloudVisible"))

        // 渲染门：EarthGlobePass 确实读快照两门（防「开关翻了布尔没人读」的假接线）。
        val passSrc = read("io/legado/app/ui/map/globe/host/EarthGlobePass.kt")
        assertTrue(passSrc.contains("snapshot.atmosVisible"))
        assertTrue(passSrc.contains("snapshot.cloudVisible"))
    }

    /** 反射字段是否布尔（含基本类型 boolean 与装箱 Boolean 两种字段形态）。 */
    private fun isBoolean(field: java.lang.reflect.Field): Boolean =
        field.type == Boolean::class.java || field.type == Boolean::class.javaPrimitiveType

    private fun sourceRoot(): File =
        sequenceOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }

    private fun read(relative: String): String = File(sourceRoot(), relative).readText()
}
