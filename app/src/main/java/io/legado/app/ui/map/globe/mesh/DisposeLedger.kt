package io.legado.app.ui.map.globe.mesh

/**
 * 3D 资源三轨释放对账台账（切片-08：离开即 dispose geometry / texture / material，即时回收）。
 *
 * 为什么只做元数据对账：当前地球仪为 Compose Canvas 程序化自绘，真实 GLES 后端留后续切片；
 * 本台账在纯 JVM 层按「几何 / 纹理 / 材质」三轨登记创建与释放计数，保证离开页面时
 * 已登记资源逐项归零可核对。真实 GL 对象（Buffer / Texture / Material）的销毁由渲染层
 * 在对应 pass 内执行，台账不持有句柄、不触发平台回收。
 *
 * 不变式：
 *  - 释放幂等：同一 handle 重复释放不重复计数；未登记 handle 的释放直接忽略；
 *  - [disposedAll] 为只读断言：三轨未释放数均为 0 才返 true，不改动台账状态；
 *  - 全部方法线程安全（枚举 + 计数在同一把锁内读写）。
 */
enum class DisposeTrack {
    /** 几何轨：顶点 / 法线 / UV / 索引缓冲（SphereGrid 等）。 */
    GEOMETRY,

    /** 纹理轨：位图 / 金字塔贴图 / 星图缓存（TextureKind 对应素材）。 */
    TEXTURE,

    /** 材质轨：着色参数 / 表面规格 / 雾与光照档位。 */
    MATERIAL,
}

class DisposeLedger {

    private val created = mutableMapOf<DisposeTrack, Int>()
    private val released = mutableMapOf<DisposeTrack, Int>()
    private val liveHandles = mutableMapOf<String, DisposeTrack>()

    /**
     * 登记一件已创建资源。同一句柄重复登记按新轨覆盖，不叠创建数。
     *
     * @param handle 资源唯一标识（几何键 / 纹理种类 / 材质名）
     * @param track 所属三轨之一
     */
    @Synchronized
    fun register(handle: String, track: DisposeTrack) {
        if (liveHandles[handle] == track) return
        // 句柄换轨：旧轨先记一次释放，避免计数悬空。
        liveHandles[handle]?.let { old -> released[old] = released.getOrDefault(old, 0) + 1 }
        liveHandles[handle] = track
        created[track] = created.getOrDefault(track, 0) + 1
    }

    /**
     * 释放一件已登记资源；幂等——重复释放 / 未登记句柄不计数、不抛异常。
     */
    @Synchronized
    fun release(handle: String, track: DisposeTrack) {
        if (liveHandles.remove(handle) != track) return
        released[track] = released.getOrDefault(track, 0) + 1
    }

    /** 某轨尚未释放的资源数；未登记轨返 0。 */
    @Synchronized
    fun outstanding(track: DisposeTrack): Int =
        created.getOrDefault(track, 0) - released.getOrDefault(track, 0)

    /** 某轨已创建总数（对账用，只读）。 */
    @Synchronized
    fun createdCount(track: DisposeTrack): Int = created.getOrDefault(track, 0)

    /** 某轨已释放总数（对账用，只读）。 */
    @Synchronized
    fun releasedCount(track: DisposeTrack): Int = released.getOrDefault(track, 0)

    /**
     * 只读断言：三轨未释放数是否全部归零。调用方不得依赖本函数做清理动作，
     * 它只回答「离开页面路径上是否还有账未销」。
     */
    @Synchronized
    fun disposedAll(): Boolean = DisposeTrack.entries.all { outstanding(it) == 0 }

    /** 释放台账内全部在册资源（离开页面路径调用）；返回释放后是否三轨归零。 */
    @Synchronized
    fun releaseAll(): Boolean {
        liveHandles.entries.forEach { (handle, track) ->
            released[track] = released.getOrDefault(track, 0) + 1
        }
        liveHandles.clear()
        return disposedAll()
    }
}
