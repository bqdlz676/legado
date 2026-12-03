package io.legado.app.core.pack

/**
 * 数据包落盘布局常量与路径拼装：下载器 / 校验器 / 安装器 / 索引四处共用同一套口径，
 * 避免各处拼字符串出现 `.part` / `.staging` 后缀漂移。
 *
 * 目录约定：
 * - `pack/<id>.part`        下载临时件（断点续传起点）；
 * - `pack/<id>.staging/`    解包暂存目录；
 * - `pack/<id>/`            正式落位目录，全部成员落位后才由 rename 出现；
 * - `pack/installed.json`   已装片索引。
 */
internal object PackLayout {

    /** 数据包根目录（相对磁盘接缝根）。 */
    const val ROOT: String = "pack"

    /** 已装片索引文件路径。 */
    const val INDEX_FILE: String = "pack/installed.json"

    /** 下载临时件路径。 */
    fun part(packId: String): String = "pack/$packId.part"

    /** 解包暂存目录路径。 */
    fun staging(packId: String): String = "pack/$packId.staging"

    /** 正式落位目录路径。 */
    fun formal(packId: String): String = "pack/$packId"

    /** 正式目录下某成员的落位路径。 */
    fun memberFile(packId: String, memberPath: String): String = "pack/$packId/$memberPath"
}
