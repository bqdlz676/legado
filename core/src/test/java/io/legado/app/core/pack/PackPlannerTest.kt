package io.legado.app.core.pack

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [PackPlanner] 规划闸口单测（纯 JVM，时机快照、空间与用户选择全部注入）。
 *
 * 覆盖：未选中不下；依赖未就绪推迟；无网 / 蜂窝 WiFi-only / 电量不足推迟并给原因；
 * 存储不足拒下；单片超预算与总预算封顶；空清单返空 Plan；依赖未选中默认自动带上入
 * addedDependencies，开关关闭拒下给 reason。
 */
class PackPlannerTest {

    private val onlineWifi = NetworkState(online = true, wifi = true)
    private val offline = NetworkState(online = false, wifi = false)
    private val cellular = NetworkState(online = true, wifi = false)
    private val charging = PowerState(charging = true, batteryPercent = 100)
    private val lowBattery = PowerState(charging = false, batteryPercent = 20)

    private fun spec(
        id: String,
        tier: PackTier = PackTier.P1,
        bytes: Long = 1024L,
        requires: List<String> = emptyList(),
        members: List<String> = listOf("dict/$id.bin"),
    ) = PackSpec(id, tier, bytes, "sha-$id", members, "1.0", requires)

    private fun planner(
        disk: MemPackDisk,
        totalBudget: Long = Long.MAX_VALUE,
        perPack: Long = Long.MAX_VALUE,
    ) = PackPlanner(StorageGuard(disk), totalBudget, perPack)

    private fun manifestOf(vararg specs: PackSpec) = PackManifest(specs.toList(), null)

    private fun selection(vararg ids: String, autoDeps: Boolean = true) =
        PackSelection(chosen = setOf(*ids), autoIncludeDependencies = autoDeps)

    @Test
    fun `未选中的片不下 只在deferred出现`() {
        val disk = MemPackDisk(free = Long.MAX_VALUE)
        val plan = planner(disk).plan(
            manifestOf(spec("p1")),
            installed = emptySet(),
            network = onlineWifi,
            power = charging,
            selection = PackSelection.empty(),
        )
        assertTrue(plan.downloads.isEmpty())
        assertTrue(requireNotNull(plan.deferred["p1"]) { "应存在未选中原因" }.contains("未选中"))
        assertTrue(plan.addedDependencies.isEmpty())
    }

    @Test
    fun `依赖未就绪 推迟并给前置片原因`() {
        val disk = MemPackDisk(free = Long.MAX_VALUE)
        val plan = planner(disk).plan(
            manifestOf(spec("p1", requires = listOf("p0-base"))),
            installed = emptySet(),
            network = onlineWifi,
            power = charging,
            selection = selection("p1"),
        )
        assertTrue(plan.downloads.isEmpty())
        val reason = requireNotNull(plan.deferred["p1"]) { "应存在未选中原因" }
        assertTrue(reason.contains("p0-base"))
    }

    @Test
    fun `无网络 推迟并给无网原因`() {
        val disk = MemPackDisk(free = Long.MAX_VALUE)
        val plan = planner(disk).plan(
            manifestOf(spec("p1")),
            installed = emptySet(),
            network = offline,
            power = charging,
            selection = selection("p1"),
        )
        assertTrue(plan.downloads.isEmpty())
        assertTrue(requireNotNull(plan.deferred["p1"]) { "应存在未选中原因" }.contains("无可用网络"))
    }

    @Test
    fun `P2蜂窝网络 推迟仅WiFi原因`() {
        val disk = MemPackDisk(free = Long.MAX_VALUE)
        val plan = planner(disk).plan(
            manifestOf(spec("p2", tier = PackTier.P2)),
            installed = emptySet(),
            network = cellular,
            power = charging,
            selection = selection("p2"),
        )
        assertTrue(plan.downloads.isEmpty())
        assertTrue(requireNotNull(plan.deferred["p2"]) { "应存在未选中原因" }.contains("WiFi"))
    }

    @Test
    fun `P2电量不足 推迟充电或高电量原因`() {
        val disk = MemPackDisk(free = Long.MAX_VALUE)
        val plan = planner(disk).plan(
            manifestOf(spec("p2", tier = PackTier.P2)),
            installed = emptySet(),
            network = onlineWifi,
            power = lowBattery,
            selection = selection("p2"),
        )
        assertTrue(plan.downloads.isEmpty())
        assertTrue(requireNotNull(plan.deferred["p2"]) { "应存在未选中原因" }.contains("电量不足"))
    }

    @Test
    fun `存储不足 拒下并给空间原因`() {
        val disk = MemPackDisk(free = 100L)
        val plan = planner(disk).plan(
            manifestOf(spec("p1", bytes = 1000L)),
            installed = emptySet(),
            network = onlineWifi,
            power = charging,
            selection = selection("p1"),
        )
        assertTrue(plan.downloads.isEmpty())
        assertTrue(requireNotNull(plan.deferred["p1"]) { "应存在未选中原因" }.contains("存储不足"))
    }

    @Test
    fun `单片超预算 推迟并给预算原因`() {
        val disk = MemPackDisk(free = Long.MAX_VALUE)
        val plan = planner(disk, perPack = 500L).plan(
            manifestOf(spec("p1", bytes = 1000L)),
            installed = emptySet(),
            network = onlineWifi,
            power = charging,
            selection = selection("p1"),
        )
        assertTrue(plan.downloads.isEmpty())
        assertTrue(requireNotNull(plan.deferred["p1"]) { "应存在未选中原因" }.contains("单片超预算"))
    }

    @Test
    fun `本批总预算封顶 超出片顺延`() {
        val disk = MemPackDisk(free = Long.MAX_VALUE)
        val plan = planner(disk, totalBudget = 1000L).plan(
            manifestOf(spec("a", bytes = 600L), spec("b", bytes = 600L)),
            installed = emptySet(),
            network = onlineWifi,
            power = charging,
            selection = selection("a", "b"),
        )
        assertEquals("首片进本批", 1, plan.downloads.size)
        assertEquals("a", plan.downloads.first().packId)
        assertTrue(requireNotNull(plan.deferred["b"]) { "应存在未选中原因" }.contains("总预算封顶"))
    }

    @Test
    fun `前置就绪时机满足 进入下载表`() {
        val disk = MemPackDisk(free = Long.MAX_VALUE)
        val plan = planner(disk).plan(
            manifestOf(spec("p1", requires = listOf("p0-base"))),
            installed = setOf("p0-base"),
            network = onlineWifi,
            power = charging,
            selection = selection("p1"),
        )
        assertEquals(1, plan.downloads.size)
        assertEquals("p1", plan.downloads.first().packId)
        assertTrue(plan.deferred.isEmpty())
    }

    @Test
    fun `空清单 返空Plan不抛`() {
        val disk = MemPackDisk(free = Long.MAX_VALUE)
        val empty = PackManifest.empty("清单文件缺失")
        val plan = planner(disk).plan(empty, emptySet(), onlineWifi, charging, selection("p1"))
        assertTrue(plan.downloads.isEmpty())
        assertTrue(plan.deferred.isEmpty())
    }

    @Test
    fun `已装片 不进下载也不进推迟`() {
        val disk = MemPackDisk(free = Long.MAX_VALUE)
        val plan = planner(disk).plan(
            manifestOf(spec("p1")),
            installed = setOf("p1"),
            network = offline,
            power = charging,
            selection = selection("p1"),
        )
        assertTrue(plan.downloads.isEmpty())
        assertFalse("已装片不是推迟", plan.deferred.containsKey("p1"))
    }

    @Test
    fun `依赖未选中 默认自动带上并入addedDependencies`() {
        val disk = MemPackDisk(free = Long.MAX_VALUE)
        val dep = spec("dep", bytes = 2048L, members = listOf("dict/dep.bin"))
        val main = spec("main", requires = listOf("dep"))
        val plan = planner(disk).plan(
            manifestOf(main, dep),
            installed = emptySet(),
            network = onlineWifi,
            power = charging,
            selection = selection("main"),
        )
        assertEquals("主片与自动带上的依赖都进本批", 2, plan.downloads.size)
        assertEquals(listOf("dep"), plan.addedDependencies)
        assertTrue(plan.deferred.isEmpty())
    }

    @Test
    fun `依赖未选中 自动带上关闭 拒下并给reason`() {
        val disk = MemPackDisk(free = Long.MAX_VALUE)
        val dep = spec("dep", members = listOf("dict/dep.bin"))
        val main = spec("main", requires = listOf("dep"))
        val plan = planner(disk).plan(
            manifestOf(main, dep),
            installed = emptySet(),
            network = onlineWifi,
            power = charging,
            selection = selection("main", autoDeps = false),
        )
        assertTrue(plan.downloads.isEmpty())
        assertTrue(requireNotNull(plan.deferred["main"]) { "应存在未选中原因" }.contains("依赖未选中"))
        assertTrue(plan.addedDependencies.isEmpty())
    }
}
