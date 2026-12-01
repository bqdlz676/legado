package io.legado.app.core.campaign

import io.legado.app.core.port.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * 地形遮蔽高度差模型单测（纯 JVM，不依赖 Android / Compose 运行时）。
 *
 * 锁定口径：棱线 / 林地 / 城墙三类各自主路径按高度差阈值遮断；多条命中取最高遮挡，
 * 同高按类型序（RIDGE > FOREST > WALL）；高程缺失、地形未知、两点重合、超距、测量值
 * 异常一律落 InsufficientData，不许猜通视；密度 0、墙高 0、棱线低于基线按通视收口。
 */
class TerrainOcclusionModelTest {

    private fun observer(elevationM: Double? = 500.0) = GeoPoint(
        lat = 28.00,
        lng = 106.50,
        elevationM = elevationM,
    )

    private fun target(elevationM: Double? = 520.0, lat: Double = 28.10, lng: Double = 106.60) =
        GeoPoint(lat = lat, lng = lng, elevationM = elevationM)

    private fun snapshot(
        terrainKind: TerrainKind = TerrainKind.MOUNTAIN,
        ridge: RidgeOccluder? = null,
        forest: ForestOccluder? = null,
        wall: WallOccluder? = null,
        observer: GeoPoint = observer(),
        target: GeoPoint = target(),
    ) = OcclusionSnapshot(
        observer = observer,
        target = target,
        terrainKind = terrainKind,
        ridge = ridge,
        forest = forest,
        wall = wall,
    )

    @Test
    fun `ridge crest above baseline occludes sightline`() {
        // 主路径①：棱线高出基线 90 米（> 30 米阈值），必须判 RIDGE 遮蔽并回源高差。
        val verdict = TerrainOcclusionModel.judgeRidge(
            snapshot(ridge = RidgeOccluder(crestElevationM = 600.0, crestFraction = 0.5)),
        )
        assertTrue("棱线高于基线应遮蔽", verdict is OcclusionVerdict.Occluded)
        val occluded = verdict as OcclusionVerdict.Occluded
        assertEquals("遮蔽类型为山地棱线", OcclusionType.RIDGE, occluded.type)
        assertEquals("高差回源：600 - 基线 510 = 90 米", 90.0, occluded.heightDiffM, 1e-9)
    }

    @Test
    fun `dense forest canopy occludes sightline`() {
        // 主路径②：密度 0.9 × 冠高 60 = 有效抬升 54 米（> 阈值），必须判 FOREST 遮蔽。
        val verdict = TerrainOcclusionModel.judgeForest(
            snapshot(
                terrainKind = TerrainKind.FOREST,
                forest = ForestOccluder(density = 0.9, canopyHeightM = 60.0),
            ),
        )
        assertTrue("密林冠层应遮蔽", verdict is OcclusionVerdict.Occluded)
        val occluded = verdict as OcclusionVerdict.Occluded
        assertEquals("遮蔽类型为林地", OcclusionType.FOREST, occluded.type)
        assertEquals("有效抬升回源：60 × 0.9 = 54 米", 54.0, occluded.heightDiffM, 1e-9)
    }

    @Test
    fun `tall fortified wall occludes sightline`() {
        // 主路径③：墙高 45 米（> 阈值），必须判 WALL 遮蔽并回源墙高。
        val verdict = TerrainOcclusionModel.judgeWall(
            snapshot(
                terrainKind = TerrainKind.FORTIFIED,
                wall = WallOccluder(wallHeightM = 45.0),
            ),
        )
        assertTrue("高墙应遮蔽", verdict is OcclusionVerdict.Occluded)
        val occluded = verdict as OcclusionVerdict.Occluded
        assertEquals("遮蔽类型为城墙", OcclusionType.WALL, occluded.type)
        assertEquals("高差回源墙高 45 米", 45.0, occluded.heightDiffM, 1e-9)
    }

    @Test
    fun `two occluders hit picks the higher height diff`() {
        // 双类命中取最高：棱线抬升 40 米，林地有效抬升 54 米，必须取林地（54 > 40）。
        val verdict = TerrainOcclusionModel.synthesize(
            snapshot(
                ridge = RidgeOccluder(crestElevationM = 550.0, crestFraction = 0.5),
                forest = ForestOccluder(density = 0.9, canopyHeightM = 60.0),
            ),
        )
        assertTrue("两类同时命中应遮蔽", verdict is OcclusionVerdict.Occluded)
        val occluded = verdict as OcclusionVerdict.Occluded
        assertEquals("取高差更高的林地", OcclusionType.FOREST, occluded.type)
        assertEquals("回源林地高差 54 米", 54.0, occluded.heightDiffM, 1e-9)
    }

    @Test
    fun `equal height diff breaks tie by fixed type order`() {
        // 平局类型序：棱线与城墙同高差 40 米，按 RIDGE > FOREST > WALL 序取棱线。
        val verdict = TerrainOcclusionModel.synthesize(
            snapshot(
                ridge = RidgeOccluder(crestElevationM = 550.0, crestFraction = 0.5),
                wall = WallOccluder(wallHeightM = 40.0),
            ),
        )
        assertTrue("同高差应遮蔽", verdict is OcclusionVerdict.Occluded)
        val occluded = verdict as OcclusionVerdict.Occluded
        assertEquals("平局按类型序首条取棱线", OcclusionType.RIDGE, occluded.type)
        assertEquals("高差回源 40 米", 40.0, occluded.heightDiffM, 1e-9)
    }

    @Test
    fun `missing observer elevation yields insufficient data`() {
        // 高程缺失：观察点高程为 null，落 InsufficientData，不按零高程兜底。
        val verdict = TerrainOcclusionModel.synthesize(
            snapshot(observer = observer(elevationM = null)),
        )
        assertTrue("缺高程应数据不足", verdict is OcclusionVerdict.InsufficientData)
        val missing = verdict as OcclusionVerdict.InsufficientData
        assertTrue("理由应点明高程缺失", missing.reason.contains("高程"))
        if (verdict is OcclusionVerdict.Clear) {
            fail("缺高程不得默认通视")
        }
    }

    @Test
    fun `unknown terrain kind yields insufficient data`() {
        // 地形类型未知：快照未识别分类，落 InsufficientData，不猜开阔平地通视。
        val verdict = TerrainOcclusionModel.synthesize(
            snapshot(
                terrainKind = TerrainKind.UNKNOWN,
                ridge = RidgeOccluder(crestElevationM = 600.0, crestFraction = 0.5),
            ),
        )
        assertTrue("地形未知应数据不足", verdict is OcclusionVerdict.InsufficientData)
        val missing = verdict as OcclusionVerdict.InsufficientData
        assertTrue("理由应点明地形类型未知", missing.reason.contains("地形类型"))
    }

    @Test
    fun `coincident observer and target yields insufficient data`() {
        // 两点重合：视线距离为零属退化几何，落 InsufficientData，不按通视收口。
        val verdict = TerrainOcclusionModel.synthesize(
            snapshot(
                terrainKind = TerrainKind.OPEN,
                target = target(lat = 28.00, lng = 106.50),
            ),
        )
        assertTrue("两点重合应数据不足", verdict is OcclusionVerdict.InsufficientData)
        val missing = verdict as OcclusionVerdict.InsufficientData
        assertTrue("理由应点明重合", missing.reason.contains("重合"))
    }

    @Test
    fun `negative reported wall height yields insufficient data`() {
        // 负高程差：上报墙高 -5 米属符号颠倒 / 数据异常，落 InsufficientData，不按无墙兜底。
        val verdict = TerrainOcclusionModel.judgeWall(
            snapshot(
                terrainKind = TerrainKind.FORTIFIED,
                wall = WallOccluder(wallHeightM = -5.0),
            ),
        )
        assertTrue("负墙高应数据不足", verdict is OcclusionVerdict.InsufficientData)
        val missing = verdict as OcclusionVerdict.InsufficientData
        assertTrue("理由应点明高度为负", missing.reason.contains("负"))
    }

    @Test
    fun `extreme distance beyond effective range yields insufficient data`() {
        // 极远距离：目标距观察点约 260 公里，超出 20 公里有效判定上沿，落数据不足。
        val verdict = TerrainOcclusionModel.synthesize(
            snapshot(
                terrainKind = TerrainKind.OPEN,
                target = target(lat = 30.00, lng = 108.00),
            ),
        )
        assertTrue("超距应数据不足", verdict is OcclusionVerdict.InsufficientData)
        val missing = verdict as OcclusionVerdict.InsufficientData
        assertTrue("理由应点明超出有效判定范围", missing.reason.contains("超出"))
    }

    @Test
    fun `zero forest density clears sightline`() {
        // 林地密度为 0：无林木，有效冠层抬升为 0，本类型通视。
        val verdict = TerrainOcclusionModel.judgeForest(
            snapshot(
                terrainKind = TerrainKind.FOREST,
                forest = ForestOccluder(density = 0.0, canopyHeightM = 60.0),
            ),
        )
        assertTrue("密度为 0 应通视", verdict is OcclusionVerdict.Clear)
    }

    @Test
    fun `zero wall height clears sightline`() {
        // 城墙高度为 0：无墙，本类型通视。
        val verdict = TerrainOcclusionModel.judgeWall(
            snapshot(
                terrainKind = TerrainKind.FORTIFIED,
                wall = WallOccluder(wallHeightM = 0.0),
            ),
        )
        assertTrue("墙高为 0 应通视", verdict is OcclusionVerdict.Clear)
    }

    @Test
    fun `ridge crest below baseline clears sightline`() {
        // 边界：棱线低于基线 10 米，不构成遮断，本类型通视而非遮蔽。
        val verdict = TerrainOcclusionModel.judgeRidge(
            snapshot(ridge = RidgeOccluder(crestElevationM = 500.0, crestFraction = 0.5)),
        )
        assertTrue("棱线低于基线应通视", verdict is OcclusionVerdict.Clear)
    }

    @Test
    fun `open plain with no occluder clears sightline`() {
        // 主路径·开阔平地：无三类遮蔽体预期，合成结论直接通视。
        val verdict = TerrainOcclusionModel.synthesize(
            snapshot(terrainKind = TerrainKind.OPEN),
        )
        assertTrue("开阔平地应通视", verdict is OcclusionVerdict.Clear)
    }
}
