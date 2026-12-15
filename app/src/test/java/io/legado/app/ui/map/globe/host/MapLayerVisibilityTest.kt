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
 * 大气 / 云层 / 河流 / 等高线 / 卫星底图可见性门单测（纯 JVM，不引 Android / Compose）。
 *
 * 覆盖：默认值、toggle 往返、关闭后快照对应字段为关、另一层不受牵连、重开恢复、
 * apply 不改入参、渲染门读快照字段、以及「可见性布尔只存一份」的结构断言。
 * 口径：渲染侧 EarthGlobePass 只读 FrameSnapshot.atmosVisible / cloudVisible /
 * riverVisible / contourVisible / satelliteVisible；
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
    fun `默认河流开、等高线卫星关，首帧快照三门按默认取值`() {
        val host = newHost()
        val snapshot = host.frame(0.016, System.currentTimeMillis())
        assertTrue(snapshot.riverVisible)
        assertFalse(snapshot.contourVisible)
        assertFalse(snapshot.satelliteVisible)
    }

    @Test
    fun `toggle 河流开关往返翻转`() {
        val toggles = MapLayerToggles()
        assertTrue(toggles.isOn(MapLayer.RIVER))
        assertFalse(toggles.toggle(MapLayer.RIVER))
        assertTrue(toggles.toggle(MapLayer.RIVER))
    }

    @Test
    fun `toggle 等高线卫星开关往返翻转`() {
        val toggles = MapLayerToggles()
        assertTrue(toggles.toggle(MapLayer.CONTOUR))
        assertFalse(toggles.toggle(MapLayer.CONTOUR))
        assertTrue(toggles.toggle(MapLayer.SATELLITE))
        assertFalse(toggles.toggle(MapLayer.SATELLITE))
    }

    @Test
    fun `关闭河流只翻 riverVisible，不牵连等高线卫星门`() {
        val host = newHost()
        host.layerToggles.setOn(MapLayer.CONTOUR, true)
        host.layerToggles.setOn(MapLayer.SATELLITE, true)
        host.layerToggles.setOn(MapLayer.RIVER, false)
        val snapshot = host.frame(0.016, System.currentTimeMillis())
        assertFalse(snapshot.riverVisible)
        assertTrue(snapshot.contourVisible)
        assertTrue(snapshot.satelliteVisible)
    }

    @Test
    fun `等高线开关往返：开 contourVisible 为真、关为假，卫星门不动`() {
        val host = newHost()
        host.layerToggles.setOn(MapLayer.CONTOUR, true)
        assertTrue(host.frame(0.016, System.currentTimeMillis()).contourVisible)
        host.layerToggles.setOn(MapLayer.CONTOUR, false)
        val snapshot = host.frame(0.016, System.currentTimeMillis())
        assertFalse(snapshot.contourVisible)
        assertFalse(snapshot.satelliteVisible)
    }

    @Test
    fun `卫星开关往返：开 satelliteVisible 为真、关为假，等高线门不动`() {
        val host = newHost()
        host.layerToggles.setOn(MapLayer.SATELLITE, true)
        assertTrue(host.frame(0.016, System.currentTimeMillis()).satelliteVisible)
        host.layerToggles.setOn(MapLayer.SATELLITE, false)
        val snapshot = host.frame(0.016, System.currentTimeMillis())
        assertFalse(snapshot.satelliteVisible)
        assertFalse(snapshot.contourVisible)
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
        // 可见性门名片段：大气 / 云层 / 河流 / 等高线 / 卫星；scene 内不允许出现同名布尔。
        val gateNameFragments = listOf("atmos", "cloud", "river", "contour", "satellite")
        assertFalse(sceneFields.any { isBoolean(it) && gateNameFragments.any { f -> it.name.contains(f, true) } })

        // 门面：不另存各图层可见性布尔。
        val controllerFields = GlobeController::class.java.declaredFields
        assertFalse(controllerFields.any { isBoolean(it) && gateNameFragments.any { f -> it.name.contains(f, true) } })

        // 快照：各门是不可变 val，不存在 var 第二份可写状态。默认值与开关默认口径一致：
        // 大气 / 云层 / 河流默认 true，等高线 / 卫星默认 false。
        val snapshotSrc = read("io/legado/app/ui/map/globe/render/FrameSnapshot.kt")
        assertTrue(snapshotSrc.contains("val atmosVisible: Boolean = true"))
        assertTrue(snapshotSrc.contains("val cloudVisible: Boolean = true"))
        assertTrue(snapshotSrc.contains("val riverVisible: Boolean = true"))
        assertTrue(snapshotSrc.contains("val contourVisible: Boolean = false"))
        assertTrue(snapshotSrc.contains("val satelliteVisible: Boolean = false"))
        assertFalse(snapshotSrc.contains("var atmosVisible"))
        assertFalse(snapshotSrc.contains("var cloudVisible"))
        assertFalse(snapshotSrc.contains("var riverVisible"))
        assertFalse(snapshotSrc.contains("var contourVisible"))
        assertFalse(snapshotSrc.contains("var satelliteVisible"))

        // 渲染门：EarthGlobePass 确实读快照各门（防「开关翻了布尔没人读」的假接线）。
        val passSrc = read("io/legado/app/ui/map/globe/host/EarthGlobePass.kt")
        assertTrue(passSrc.contains("snapshot.atmosVisible"))
        assertTrue(passSrc.contains("snapshot.cloudVisible"))
        assertTrue(passSrc.contains("snapshot.riverVisible"))
        assertTrue(passSrc.contains("snapshot.contourVisible"))
        assertTrue(passSrc.contains("snapshot.satelliteVisible"))
    }

    /** 反射字段是否布尔（含基本类型 boolean 与装箱 Boolean 两种字段形态）。 */
    private fun isBoolean(field: java.lang.reflect.Field): Boolean =
        field.type == Boolean::class.java || field.type == Boolean::class.javaPrimitiveType

    private fun sourceRoot(): File =
        sequenceOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }

    private fun read(relative: String): String = File(sourceRoot(), relative).readText()
}
