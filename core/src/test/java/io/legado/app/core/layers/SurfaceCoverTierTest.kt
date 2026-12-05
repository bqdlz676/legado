package io.legado.app.core.layers

import io.legado.app.core.layers.SurfaceCoverTier.REASON_COORD_OUT_OF_RANGE
import io.legado.app.core.layers.SurfaceCoverTier.REASON_NONFINITE_COORD
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * [SurfaceCoverTier] 地表覆盖分档内核单测（纯 JVM，只用 org.junit）。
 *
 * 锁定切片-17 七类覆盖与色值、切片-17:30 雪线高程口径、切片-27:323 雪面 alpha 0.85、
 * 切片-20:42 极地 66.5°、切片-20:43 夜间压暗 0.15；缺高程 / 缺季节 / 缺坡度 / 缩放档 0 /
 * 越界 / 非有限 / 海平面下 / 极地 / 赤道 / 十万次批量确定性各有封闭分支。每条用例标注
 * 「改坏哪条生产规则会让它红」。
 */
class SurfaceCoverTierTest {

    /** 夹具快捷裁决；默认点落在温带中山、缓坡、秋季、白昼、缩放档 3。 */
    private fun resolve(
        lat: Double = 34.0,
        lng: Double = 108.0,
        elev: Double? = 1000.0,
        slope: Double? = 5.0,
        season: Season? = Season.AUTUMN,
        isNight: Boolean = false,
        zoomTier: Int = 3,
        builtUp: Boolean = false,
    ): CoverVerdict = SurfaceCoverTier.resolve(lat, lng, elev, slope, season, isNight, zoomTier, builtUp)

    /** 从裁决里取档位；Rejected 直接判失败，避免下游空指针掩盖拒绝原因。 */
    private fun tierOf(verdict: CoverVerdict): CoverTier = when (verdict) {
        is CoverVerdict.Resolved -> verdict.tier
        is CoverVerdict.Degraded -> verdict.tier
        is CoverVerdict.Rejected -> throw AssertionError("应为可出档位，实得 Rejected：${verdict.reason}")
    }

    @Test
    fun `forest mid elevation gentle slope resolves deep green forest`() {
        // 红点：中山缓坡被误判成草地 / 裸土，或色名色值对不上切片-17:11。
        val tier = tierOf(resolve(elev = 1000.0, slope = 5.0))
        assertEquals("类型为森林", CoverType.FOREST, tier.type)
        assertEquals("色名为深绿", "深绿", tier.colorName)
        assertEquals("色值 #2D5A27", "#2D5A27", tier.hex)
        assertEquals("森林为不透明档", AlphaTier.SOLID, tier.alpha)
        assertEquals("森林混合权重", 0.85f, tier.blendWeight, 0.0001f)
        assertTrue("近档显示纹理细节", tier.showTextureDetail)
        assertFalse("森林非季节敏感类型", tier.seasonSensitive)
    }

    @Test
    fun `shrub grass highland resolves yellow green grass`() {
        // 红点：亚高山草地被误判森林，或色名色值对不上切片-17:12。
        val tier = tierOf(resolve(elev = 2500.0, slope = 5.0))
        assertEquals("类型为灌木/草地", CoverType.SHRUB_GRASS, tier.type)
        assertEquals("色名为黄绿", "黄绿", tier.colorName)
        assertEquals("色值 #7A9A3A", "#7A9A3A", tier.hex)
        assertEquals("草地混合权重", 0.80f, tier.blendWeight, 0.0001f)
        assertTrue("草地为季节敏感类型（色相季相偏移归渲染层）", tier.seasonSensitive)
    }

    @Test
    fun `bare soil lowland outside arid belt resolves ochre brown soil`() {
        // 红点：低地裸土被误判沙漠，或色名色值对不上切片-17:13。
        val tier = tierOf(resolve(lat = 10.0, elev = 100.0, slope = 5.0))
        assertEquals("类型为裸土/农田", CoverType.BARE_SOIL_FARMLAND, tier.type)
        assertEquals("色名为赭褐", "赭褐", tier.colorName)
        assertEquals("色值 #A08060", "#A08060", tier.hex)
        assertEquals("裸土混合权重", 0.75f, tier.blendWeight, 0.0001f)
    }

    @Test
    fun `desert arid lowland resolves sand yellow desert`() {
        // 红点：干旱带低地被误判裸土，或色名色值对不上切片-17:14。
        val tier = tierOf(resolve(lat = 32.0, elev = 120.0, slope = 1.0))
        assertEquals("类型为沙漠", CoverType.DESERT, tier.type)
        assertEquals("色名为沙黄", "沙黄", tier.colorName)
        assertEquals("色值 #D4B896", "#D4B896", tier.hex)
        assertEquals("沙漠混合权重", 0.75f, tier.blendWeight, 0.0001f)
    }

    @Test
    fun `snowline above 3500 resolves white snow overlay`() {
        // 红点：雪线被读覆盖图植被色，或雪面未走半透叠加档（切片-17:30 / 切片-27:323）。
        val tier = tierOf(resolve(elev = 3800.0, slope = 5.0))
        assertEquals("类型为雪线", CoverType.SNOW_LINE, tier.type)
        assertEquals("色名为白色", "白色", tier.colorName)
        assertEquals("色值 #F0F0EE", "#F0F0EE", tier.hex)
        assertEquals("雪面半透叠加档", AlphaTier.SNOW_OVERLAY, tier.alpha)
        assertEquals("雪面 alpha 0.85", 0.85, tier.alpha.factor, 0.0001)
        assertEquals("雪线混合权重", 0.60f, tier.blendWeight, 0.0001f)
        assertTrue("雪线为季节敏感类型", tier.seasonSensitive)
    }

    @Test
    fun `water flat below sea level resolves blue water`() {
        // 红点：低平洼地水域被误判裸土 / 沙漠，或色名色值对不上切片-17:16。
        val tier = tierOf(resolve(elev = -20.0, slope = 1.0))
        assertEquals("类型为水域", CoverType.WATER, tier.type)
        assertEquals("色名为蓝", "蓝", tier.colorName)
        assertEquals("色值 #3C6E8A", "#3C6E8A", tier.hex)
        assertEquals("水域混合权重", 0.80f, tier.blendWeight, 0.0001f)
        assertEquals("水域为不透明档", AlphaTier.SOLID, tier.alpha)
        assertTrue("海平面下洼地留痕", tier.flags.contains(Degradation.BELOW_SEA_LEVEL))
    }

    @Test
    fun `built up marker resolves urban grey brown`() {
        // 红点：都城格未被标记为城市，或色名色值对不上切片-17:17。
        val tier = tierOf(resolve(elev = 200.0, builtUp = true))
        assertEquals("类型为城市/建成区", CoverType.URBAN, tier.type)
        assertEquals("色名为灰褐", "灰褐", tier.colorName)
        assertEquals("色值 #8A7A6A", "#8A7A6A", tier.hex)
        assertEquals("城市混合权重", 0.80f, tier.blendWeight, 0.0001f)
    }

    @Test
    fun `night dims brightness without changing type or color name`() {
        // 红点：夜间把类型 / 色名一并换掉，违反「夜间只降明度不改类型」。
        val day = tierOf(resolve(isNight = false))
        val night = tierOf(resolve(isNight = true))
        assertEquals("夜间类型不变", day.type, night.type)
        assertEquals("夜间色名不变", day.colorName, night.colorName)
        assertEquals("夜间明度档", BrightnessTier.NIGHT_DIM, night.brightness)
        assertEquals("夜间压暗因子 0.15", 0.15, night.brightness.factor, 0.0001)
        assertEquals("白昼明度档", BrightnessTier.DAY, day.brightness)
    }

    @Test
    fun `winter lowers snowline summer raises it`() {
        // 红点：季节不影响雪线阈值，或夏冬季阈值方向判反。
        val winter = tierOf(resolve(elev = 3200.0, season = Season.WINTER))
        val summer = tierOf(resolve(elev = 3200.0, season = Season.SUMMER))
        assertEquals("冬季 3200m 入雪线", CoverType.SNOW_LINE, winter.type)
        assertEquals("夏季 3200m 未入雪线", CoverType.SHRUB_GRASS, summer.type)
    }

    @Test
    fun `season does not flip lowland vegetation type`() {
        // 红点：季相把森林整体翻成别的类型（切片-27:217：森林永远是森林）。
        val winter = tierOf(resolve(elev = 1000.0, season = Season.WINTER))
        val summer = tierOf(resolve(elev = 1000.0, season = Season.SUMMER))
        assertEquals("冬季低地仍为森林", CoverType.FOREST, winter.type)
        assertEquals("夏季低地仍为森林", CoverType.FOREST, summer.type)
    }

    @Test
    fun `out of range coordinates are rejected without tier`() {
        // 红点：越界点被静默夹取后照常出档位。
        val latHigh = resolve(lat = 91.0)
        val lngHigh = resolve(lng = 181.0)
        val latLow = resolve(lat = -91.0)
        assertTrue("纬度越界拒绝", latHigh is CoverVerdict.Rejected)
        assertTrue("经度越界拒绝", lngHigh is CoverVerdict.Rejected)
        assertTrue("南纬越界拒绝", latLow is CoverVerdict.Rejected)
        assertTrue("越界原因非空", (latHigh as CoverVerdict.Rejected).reason.isNotEmpty())
        assertEquals("越界原因文案", REASON_COORD_OUT_OF_RANGE, latHigh.reason)
    }

    @Test
    fun `negative elevation steep basin keeps below sea level flag`() {
        // 红点：海平面下陡坡被当成水域，或负高程被拒成非法输入。
        val verdict = resolve(elev = -154.0, slope = 30.0)
        assertTrue("陡坡洼地可出档位", verdict is CoverVerdict.Resolved)
        val tier = (verdict as CoverVerdict.Resolved).tier
        assertEquals("陡坡按裸土坡分档", CoverType.BARE_SOIL_FARMLAND, tier.type)
        assertTrue("留痕海平面下", tier.flags.contains(Degradation.BELOW_SEA_LEVEL))
    }

    @Test
    fun `polar latitude above 66 5 falls back to snow with flag`() {
        // 红点：极地未按持久积雪兜底，或兜底不留 POLAR_FALLBACK 标记。
        val north = tierOf(resolve(lat = 78.0, elev = 100.0))
        val south = tierOf(resolve(lat = -70.0, elev = 100.0))
        assertEquals("北极兜底积雪", CoverType.SNOW_LINE, north.type)
        assertEquals("南极兜底积雪", CoverType.SNOW_LINE, south.type)
        assertTrue("北极留痕极地兜底", north.flags.contains(Degradation.POLAR_FALLBACK))
        assertTrue("南极留痕极地兜底", south.flags.contains(Degradation.POLAR_FALLBACK))
    }

    @Test
    fun `equator point classifies normally without polar fallback`() {
        // 红点：赤道点被误打极地标记，或越进特殊分支。
        val tier = tierOf(resolve(lat = 0.0, elev = 1000.0))
        assertEquals("赤道中山为森林", CoverType.FOREST, tier.type)
        assertFalse("赤道无极地兜底标记", tier.flags.contains(Degradation.POLAR_FALLBACK))
    }

    @Test
    fun `missing elevation degrades with provisional grass`() {
        // 红点：缺高程被兜底成默认具体类型，或静默出 Resolved 不留缺失标记。
        val verdict = resolve(elev = null)
        assertTrue("缺高程落降级结论", verdict is CoverVerdict.Degraded)
        val degraded = verdict as CoverVerdict.Degraded
        assertEquals("缺高程 provisional 为草地", CoverType.SHRUB_GRASS, degraded.tier.type)
        assertTrue("留痕缺高程", degraded.flags.contains(Degradation.MISSING_ELEVATION))
        assertTrue("降级原因非空", degraded.reason.isNotEmpty())
    }

    @Test
    fun `missing season degrades and uses neutral snowline`() {
        // 红点：缺季节被推算成某个时令，或缺季不出降级标记。
        val belowNeutral = tierOf(resolve(elev = 3200.0, season = null))
        val verdict = resolve(elev = 3200.0, season = null)
        assertTrue("缺季节落降级结论", verdict is CoverVerdict.Degraded)
        assertTrue("留痕缺季节", (verdict as CoverVerdict.Degraded).flags.contains(Degradation.MISSING_SEASON))
        assertEquals("缺季节按中性 3500m 雪线", CoverType.SHRUB_GRASS, belowNeutral.type)
        val atNeutral = tierOf(resolve(elev = 3500.0, season = null))
        assertEquals("中性雪线 3500m 入雪线", CoverType.SNOW_LINE, atNeutral.type)
    }

    @Test
    fun `missing slope degrades without slope band`() {
        // 红点：缺坡度被当成平坦 / 陡坡参与分档，或不留缺失标记。
        val verdict = resolve(slope = null)
        assertTrue("缺坡度落降级结论", verdict is CoverVerdict.Degraded)
        val degraded = verdict as CoverVerdict.Degraded
        assertTrue("留痕缺坡度", degraded.flags.contains(Degradation.MISSING_SLOPE))
        assertEquals("无坡度信号按高程带分档", CoverType.FOREST, degraded.tier.type)
    }

    @Test
    fun `zero zoom tier disables texture detail`() {
        // 红点：缩放档 0 仍开纹理细节，或未留非法远档标记。
        val verdict = resolve(zoomTier = 0)
        assertTrue("缩放档 0 落降级结论", verdict is CoverVerdict.Degraded)
        val degraded = verdict as CoverVerdict.Degraded
        assertTrue("留痕缩放档为 0", degraded.flags.contains(Degradation.ZERO_ZOOM_TIER))
        assertFalse("缩放档 0 关闭纹理细节", degraded.tier.showTextureDetail)
    }

    @Test
    fun `steep slope overrides vegetation band to bare soil`() {
        // 红点：陡坡被高程植被带盖过，没让位给坡面裸土。
        val tier = tierOf(resolve(elev = 1000.0, slope = 35.0))
        assertEquals("陡坡为裸土/农田", CoverType.BARE_SOIL_FARMLAND, tier.type)
    }

    @Test
    fun `non finite inputs are rejected`() {
        // 红点：NaN / 无穷走了比较分支，产出半残档位。
        val nanLat = resolve(lat = Double.NaN)
        val nanElev = resolve(elev = Double.NaN)
        val nanSlope = resolve(slope = Double.NaN)
        assertTrue("纬度非有限拒绝", nanLat is CoverVerdict.Rejected)
        assertTrue("高程非有限拒绝", nanElev is CoverVerdict.Rejected)
        assertTrue("坡度非有限拒绝", nanSlope is CoverVerdict.Rejected)
        assertEquals("坐标非有限文案", REASON_NONFINITE_COORD, (nanLat as CoverVerdict.Rejected).reason)
    }

    @Test
    fun `water tier does not use snow overlay alpha`() {
        // 红点：水域被错挂雪面半透档。
        val tier = tierOf(resolve(elev = -20.0, slope = 1.0))
        assertEquals("水域不挂雪面档", AlphaTier.SOLID, tier.alpha)
    }

    @Test
    fun `hundred thousand batch queries are deterministic`() {
        // 红点：裁决依赖遍历顺序 / 时钟 / 全局态，批量重复结果漂移。
        val args = arrayOf<Any>(34.0, 108.0, 1000.0, 5.0, Season.AUTUMN, false, 3, false)
        val first = SurfaceCoverTier.resolve(
            args[0] as Double, args[1] as Double, args[2] as Double, args[3] as Double,
            args[4] as Season, args[5] as Boolean, args[6] as Int, args[7] as Boolean,
        )
        assertNotNull("首条裁决非空", first)
        repeat(100_000) {
            val again = SurfaceCoverTier.resolve(
                args[0] as Double, args[1] as Double, args[2] as Double, args[3] as Double,
                args[4] as Season, args[5] as Boolean, args[6] as Int, args[7] as Boolean,
            )
            assertEquals("批量重复裁决全等", first, again)
        }
    }

    @Test
    fun `two identical inputs resolve identically`() {
        // 红点：同输入两次裁决出现分支顺序差异，data class 不等。
        val first = resolve()
        val second = resolve()
        assertEquals("两次裁决全等", first, second)
    }
}
