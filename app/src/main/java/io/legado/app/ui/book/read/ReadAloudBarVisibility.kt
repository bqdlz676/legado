package io.legado.app.ui.book.read

/**
 * 朗读控制条可见性策略（纯 JVM 判定，不持 View / Context，可离线单测）。
 *
 * 〔保留口径〕任务书 §3.3 清点表：`ReadAloudBarVisibility.kt` 标注「保留：控制条可见性策略纯函数」。
 * 旧实现内联于已下线的 `ReadAloudControls.update(menuVisible)`；控制条 UI 随 B4-26 朗读配置簇 /
 * B4-27 audio 朗读控制面 Compose 重写，本策略是新旧壳之间唯一的可见性裁决入口，不复制旧编排。
 *
 * 〔规则〕
 *  1. 朗读服务未运行（[isRun] = false）→ 控制条隐藏；
 *  2. 菜单 / 面板打开（[menuVisible] = true）→ 控制条隐藏，避免浮层互相遮挡；
 *  3. 跟随朗读位置（[following] = true）时，仅当暂停开关可用（[pauseEnabled]）才展示；
 *     非跟随（[following] = false）时，仅当位置开关可用（[positionEnabled]）才展示；
 *  4. 两个开关默认均可用，与旧版偏好缺省一致。
 *
 * 〔输入接线点〕Compose 朗读控制条重写时，布尔量分别取自：
 *  `BaseReadAloudService.isRun`、`ReadAloud.followReadAloudPosition`、菜单 / 面板打开态、
 *  偏好键 `readAloudControlsPause` / `readAloudControlsPosition`；本对象不读偏好、不持生命周期。
 */
object ReadAloudBarVisibility {

    fun shouldShow(
        isRun: Boolean,
        following: Boolean,
        menuVisible: Boolean,
        pauseEnabled: Boolean = true,
        positionEnabled: Boolean = true,
    ): Boolean = isRun && (if (following) pauseEnabled else positionEnabled) && !menuVisible
}
