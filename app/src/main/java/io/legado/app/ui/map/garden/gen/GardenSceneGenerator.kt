package io.legado.app.ui.map.garden.gen

import io.legado.app.ui.map.garden.module.ComponentCategory
import io.legado.app.ui.map.garden.module.GridBounds
import io.legado.app.ui.map.garden.module.GridCell
import io.legado.app.ui.map.garden.module.ModuleCatalog
import io.legado.app.ui.map.garden.module.ModuleConnector
import io.legado.app.ui.map.garden.module.ModuleLayout
import io.legado.app.ui.map.garden.module.ModuleSpec
import io.legado.app.ui.map.garden.module.Orientation
import io.legado.app.ui.map.garden.module.PlacedModule

/**
 * 确定性场景生成 + 坏区块隔离 + 回落预烘焙骨架（纯 JVM，零 Android / Compose 依赖）。
 *
 * 流水线：固定种子 → 按区块派生独立子种子 → 逐区块从 [ModuleCatalog.samples] 抽样板，
 * 锚点 / 朝向由 RNG 决定，经 [ModuleConnector.validateCandidate] 校验合法才落位，
 * 放不下 / 校验不通过就换下一样板重试；产出不可变 [GardenScene]。
 *
 * 设计要点：
 * - 每个区块用独立子种子，新增 / 删除区块不会打乱既有区块的布局（二阶影响：区块可独立重生成）。
 * - 区块内网格自带局部边界；入口件强制贴底边界、朝园外，避免入口口朝园内被拒。
 * - 隔离只打标记，不删除模块；渲染层通过 [GardenScene.renderableModules] 跳过坏区块。
 */
object GardenSceneGenerator {

    /** 整园 / 区块数据版本号；版本演进时由这里统一改，逐区块透传。 */
    const val DATA_VERSION = 1

    /** 单区块局部网格边长（格）。 */
    private const val CHUNK_SIZE = 8

    /** 单区块最多放置模块数；上限防止小网格塞爆导致全部重叠拒绝。 */
    private const val MAX_MODULES_PER_CHUNK = 4

    /** 单区块尝试次数上限：每个候选位最多轮一遍样板，避免死循环。 */
    private const val MAX_ATTEMPTS_PER_CHUNK = MAX_MODULES_PER_CHUNK * 6

    /** 朝向固定清单；不遍历枚举，避免不同 Kotlin 版本枚举 API 差异。 */
    private val ORIENTATIONS = listOf(
        Orientation.NORTH,
        Orientation.EAST,
        Orientation.SOUTH,
        Orientation.WEST,
    )

    /**
     * 按规格确定性生成整园场景。
     * @throws IllegalArgumentException 规格非法（区块数非正）时抛出，由 [generateOrFallback] 兜底
     * @throws IllegalStateException 生成结果完整性校验不通过时抛出
     */
    fun generate(spec: GardenGenSpec): GardenScene {
        require(spec.isValid) {
            "非法生成规格: chunksX=${spec.chunksX}, chunksY=${spec.chunksY}（必须为正整数）"
        }
        val chunks = mutableListOf<SceneChunk>()
        for (cy in 0 until spec.chunksY) {
            for (cx in 0 until spec.chunksX) {
                val index = cy * spec.chunksX + cx
                chunks.add(generateChunk(spec.seed, index))
            }
        }
        val scene = GardenScene(DATA_VERSION, chunks, cameFromFallback = false)
        validateIntegrity(scene)
        return scene
    }

    /**
     * 隔离指定区块：仅把该区块标记为 broken，其余区块模块保持可渲染。
     * 下标越界（负数 / 超出区块数）时原样返回原场景，不抛异常。
     */
    fun isolateBrokenChunk(scene: GardenScene, chunkIndex: Int): GardenScene {
        if (chunkIndex < 0 || chunkIndex >= scene.chunks.size) return scene
        val updated = scene.chunks.mapIndexed { pos, chunk ->
            if (pos == chunkIndex) chunk.copy(broken = true) else chunk
        }
        return scene.copy(chunks = updated)
    }

    /**
     * 生成失败回落入口：生成抛任意 Throwable、或结果完整性非法时，
     * 优先回落 [prebaked] 预烘焙场景（标记 [GardenScene.cameFromFallback]）；
     * prebaked 为空时回落内置最小场景，内置场景永不空白。
     */
    fun generateOrFallback(spec: GardenGenSpec, prebaked: GardenScene?): GardenScene {
        return try {
            val scene = generate(spec)
            validateIntegrity(scene)
            scene
        } catch (throwable: Throwable) {
            prebaked?.copy(cameFromFallback = true) ?: BuiltinMinimalScene.scene
        }
    }

    /** 生成单个区块：局部网格内抽样板、校验、落位。 */
    private fun generateChunk(seed: Long, index: Int): SceneChunk {
        val rng = DeterministicRng(seed xor chunkSeedMixer(index))
        val bounds = GridBounds(0, 0, CHUNK_SIZE - 1, CHUNK_SIZE - 1)
        val placed = mutableListOf<PlacedModule>()
        repeat(MAX_ATTEMPTS_PER_CHUNK) {
            if (placed.size >= MAX_MODULES_PER_CHUNK) return@repeat
            val sample = ModuleCatalog.samples[rng.nextInt(ModuleCatalog.samples.size)]
            val orientation = ORIENTATIONS[rng.nextInt(ORIENTATIONS.size)]
            val anchor = randomAnchor(rng, sample, orientation, bounds)
            val result = ModuleConnector.validateCandidate(
                sample,
                anchor,
                orientation,
                placed,
                bounds,
            )
            if (result.legal) {
                placed.add(PlacedModule(sample, anchor, orientation))
            }
        }
        return SceneChunk(
            index = index,
            modules = placed.toList(),
            dataVersion = DATA_VERSION,
            broken = false,
        )
    }

    /** 区块子种子：与全局种子异或一个位置相关常量，保证区块间序列独立。 */
    private fun chunkSeedMixer(index: Int): Long =
        // 黄金比例常量 0x9E3779B97F4A7C15 超 Long.MAX_VALUE，Kotlin 十六进制字面量不接受，
        // 改写为其二进制补码等值的负 Long，位模式完全相同。
        index.toLong() * -0x61C8864680B583EBL

    /** 在局部边界内随机选锚点；按旋转后尺寸收敛范围，避免锚点直接越界被拒。 */
    private fun randomAnchor(
        rng: DeterministicRng,
        spec: ModuleSpec,
        orientation: Orientation,
        bounds: GridBounds,
    ): GridCell {
        // 入口件：入口口必须朝园外，强制原始朝向并贴南侧边界落位，其余朝向 / 内部落位都会被校验拒绝。
        if (spec.category == ComponentCategory.ENTRANCE) {
            val (w, h) = ModuleLayout.rotatedDims(spec, Orientation.NORTH)
            val xSpan = (bounds.maxX - w + 1 - bounds.minX + 1).coerceAtLeast(1)
            val x = bounds.minX + rng.nextInt(xSpan)
            val y = bounds.maxY - h + 1
            return GridCell(x, y)
        }
        val (w, h) = ModuleLayout.rotatedDims(spec, orientation)
        val xSpan = (bounds.maxX - w + 1 - bounds.minX + 1).coerceAtLeast(1)
        val ySpan = (bounds.maxY - h + 1 - bounds.minY + 1).coerceAtLeast(1)
        val x = bounds.minX + rng.nextInt(xSpan)
        val y = bounds.minY + rng.nextInt(ySpan)
        return GridCell(x, y)
    }

    /** 完整性校验：区块列表非空、模块标识不为空；连接件合法性已在落位时校验，这里不重复跑。 */
    private fun validateIntegrity(scene: GardenScene) {
        check(scene.chunks.isNotEmpty()) { "生成场景区块列表为空" }
        check(scene.chunks.all { chunk -> chunk.modules.all { it.spec.id.isNotEmpty() } }) {
            "生成场景存在空模块"
        }
    }
}

/**
 * 内置最小预烘焙场景：任何外部预烘焙包都不可用时的最后兜底，永不空白。
 * 固定一件屋顶落在局部 (0,0)；渲染层至少有一件可渲染模块可画。
 * 置为公开便于测试与后续兜底路径直接引用。
 */
object BuiltinMinimalScene {

    val scene: GardenScene = run {
        val module = PlacedModule(ModuleCatalog.roof1x1, GridCell(0, 0), Orientation.NORTH)
        val chunk = SceneChunk(
            index = 0,
            modules = listOf(module),
            dataVersion = GardenSceneGenerator.DATA_VERSION,
            broken = false,
        )
        GardenScene(
            dataVersion = GardenSceneGenerator.DATA_VERSION,
            chunks = listOf(chunk),
            cameFromFallback = true,
        )
    }
}
