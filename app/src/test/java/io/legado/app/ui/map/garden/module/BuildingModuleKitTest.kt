package io.legado.app.ui.map.garden.module

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 组件库最小骨架与连接件协议单测：吸附坐标、朝向旋转、口匹配 / 不匹配、
 * 重叠拒绝、越界拒绝、状态变体覆盖、候选件校验。纯 JVM，无 Android 依赖。
 */
class BuildingModuleKitTest {

    private val bounds = GridBounds(minX = 0, minY = 0, maxX = 3, maxY = 3)

    @Test
    fun `roof 1x1 occupies single anchor cell`() {
        val placed = PlacedModule(ModuleCatalog.roof1x1, GridCell(2, 3), Orientation.NORTH)
        assertEquals(setOf(GridCell(2, 3)), placed.occupied)
        assertTrue(placed.ports.isEmpty())
    }

    @Test
    fun `wall 1x2 north occupies two vertical cells`() {
        val placed = PlacedModule(ModuleCatalog.wall1x2, GridCell(0, 0), Orientation.NORTH)
        assertEquals(
            setOf(GridCell(0, 0), GridCell(0, 1)),
            placed.occupied,
        )
    }

    @Test
    fun `east orientation swaps dims and occupies horizontal cells`() {
        val placed = PlacedModule(ModuleCatalog.wall1x2, GridCell(2, 2), Orientation.EAST)
        assertEquals(
            setOf(GridCell(2, 2), GridCell(3, 2)),
            placed.occupied,
        )
        val (w, h) = ModuleLayout.rotatedDims(ModuleCatalog.wall1x2, Orientation.EAST)
        assertEquals(2, w)
        assertEquals(1, h)
    }

    @Test
    fun `west orientation also swaps dims`() {
        val (w, h) = ModuleLayout.rotatedDims(ModuleCatalog.wall1x2, Orientation.WEST)
        assertEquals(2, w)
        assertEquals(1, h)
    }

    @Test
    fun `entrance 2x2 occupies four cells`() {
        val placed = PlacedModule(ModuleCatalog.entrance2x2, GridCell(0, 0), Orientation.NORTH)
        assertEquals(
            setOf(
                GridCell(0, 0), GridCell(1, 0),
                GridCell(0, 1), GridCell(1, 1),
            ),
            placed.occupied,
        )
    }

    @Test
    fun `north edge port maps to north world edge`() {
        val placed = PlacedModule(ModuleCatalog.corner1x1, GridCell(0, 0), Orientation.NORTH)
        val north = placed.ports.first { it.edge == Edge.NORTH }
        assertEquals(GridCell(0, 0), north.cell)
        assertEquals(PortType.WALL_PORT, north.type)
    }

    @Test
    fun `two facing corridors join on matching corridor ports`() {
        val a = PlacedModule(ModuleCatalog.corridor1x2, GridCell(0, 0), Orientation.NORTH)
        val b = PlacedModule(ModuleCatalog.corridor1x2, GridCell(-1, 0), Orientation.NORTH)
        val result = ModuleConnector.canJoin(a, b)
        assertTrue("facing corridors must connect", result.connected)
        assertTrue(result.links.all { it.portType == PortType.CORRIDOR_PORT })
    }

    @Test
    fun `wall port and corridor port do not match`() {
        val a = PlacedModule(ModuleCatalog.wall1x2, GridCell(0, 0), Orientation.NORTH)
        val b = PlacedModule(ModuleCatalog.corridor1x2, GridCell(-1, 0), Orientation.NORTH)
        val result = ModuleConnector.canJoin(a, b)
        assertFalse("wall vs corridor must not connect", result.connected)
    }

    @Test
    fun `entrance port does not connect to interior piece`() {
        val entrance = PlacedModule(ModuleCatalog.entrance2x2, GridCell(0, 0), Orientation.NORTH)
        val interior = PlacedModule(ModuleCatalog.corridor1x2, GridCell(0, 2), Orientation.NORTH)
        val result = ModuleConnector.canJoin(entrance, interior)
        assertFalse("entrance must not join interior", result.connected)
    }

    @Test
    fun `overlap is rejected by candidate validation`() {
        val existing = PlacedModule(ModuleCatalog.corridor1x2, GridCell(0, 0), Orientation.NORTH)
        val result = ModuleConnector.validateCandidate(
            ModuleCatalog.corridor1x2,
            GridCell(0, 0),
            Orientation.NORTH,
            listOf(existing),
            bounds,
        )
        assertFalse(result.legal)
        assertTrue(result.errors.any { it.contains("重叠") })
    }

    @Test
    fun `out of bounds placement is rejected`() {
        val result = ModuleConnector.validateCandidate(
            ModuleCatalog.corridor1x2,
            GridCell(4, 0),
            Orientation.NORTH,
            emptyList(),
            bounds,
        )
        assertFalse(result.legal)
        assertTrue(result.errors.any { it.contains("越界") })
    }

    @Test
    fun `legal placement inside bounds passes`() {
        val result = ModuleConnector.validateCandidate(
            ModuleCatalog.corridor1x2,
            GridCell(0, 0),
            Orientation.NORTH,
            emptyList(),
            bounds,
        )
        assertTrue(result.legal)
        assertTrue(result.errors.isEmpty())
    }

    @Test
    fun `entrance opening outward on boundary is accepted`() {
        val result = ModuleConnector.validateCandidate(
            ModuleCatalog.entrance2x2,
            GridCell(0, 2),
            Orientation.NORTH,
            emptyList(),
            bounds,
        )
        assertTrue("entrance toward outside must be legal: ${result.errors}", result.legal)
    }

    @Test
    fun `entrance facing inward is rejected`() {
        val result = ModuleConnector.validateCandidate(
            ModuleCatalog.entrance2x2,
            GridCell(0, 0),
            Orientation.NORTH,
            emptyList(),
            bounds,
        )
        assertFalse(result.legal)
        assertTrue(result.errors.any { it.contains("园内") })
    }

    @Test
    fun `entrance without bounds is rejected`() {
        val result = ModuleConnector.validateCandidate(
            ModuleCatalog.entrance2x2,
            GridCell(0, 0),
            Orientation.NORTH,
            emptyList(),
            null,
        )
        assertFalse(result.legal)
        assertTrue(result.errors.any { it.contains("边界") })
    }

    @Test
    fun `state variants cover four variants with distinct material keys`() {
        val variants = StateVariant.entries
        assertEquals(4, variants.size)
        assertEquals(
            setOf("完好", "破损", "苔痕", "雪覆"),
            variants.map { it.label }.toSet(),
        )
        assertEquals(
            variants.size,
            variants.map { it.materialKey }.toSet().size,
        )
    }

    @Test
    fun `catalog covers every category and all three footprints`() {
        val categories = ModuleCatalog.samples.map { it.category }.toSet()
        assertEquals(ComponentCategory.entries.toSet(), categories)
        val footprints = ModuleCatalog.samples.map { it.footprint }.toSet()
        assertTrue(footprints.contains(Footprint.SIZE_1X1))
        assertTrue(footprints.contains(Footprint.SIZE_1X2))
        assertTrue(footprints.contains(Footprint.SIZE_2X2))
    }

    @Test
    fun `summary port expands to every cell on the edge`() {
        val placed = PlacedModule(ModuleCatalog.wall1x2, GridCell(0, 0), Orientation.NORTH)
        val eastPorts = placed.ports.filter { it.edge == Edge.EAST }
        assertEquals(2, eastPorts.size)
        assertEquals(setOf(GridCell(0, 0), GridCell(0, 1)), eastPorts.map { it.cell }.toSet())
    }

    @Test
    fun `mismatched adjacent pieces produce warning but stay legal`() {
        val existing = PlacedModule(ModuleCatalog.wall1x2, GridCell(1, 0), Orientation.NORTH)
        val result = ModuleConnector.validateCandidate(
            ModuleCatalog.corridor1x2,
            GridCell(0, 0),
            Orientation.NORTH,
            listOf(existing),
            bounds,
        )
        assertTrue(result.legal)
        assertTrue(result.warnings.any { it.contains("不匹配") })
    }
}
