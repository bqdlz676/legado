# W-370 接线·打包磁盘端口落真机（AndroidPackDiskPort + boot 注入替换 null）

- 基线：`ba56be4334d9212fe5032ee9af4c81d12050688b`（wip/a2-w347）
- 范围：只在 wt-w347 工作树；未碰主工作树 legado、legado-b、wt-w344/345/346、wt-d348。
- 验证口径：禁本地编译（未跑 gradlew/gradle/javac/kotlinc）；编译 + 单测留云端 CI，标 `state: 待验`。

## ① 文件清单（绝对路径 + 职责）

1. `/home/user/Doubao/chats/38454122521460994/wt-w347/app/src/main/java/io/legado/app/help/AndroidPackDiskPort.kt`
   新建。`PackDiskPort` 生产适配器：10 个接口方法全部落地，根目录 `filesDir/pack`；路径越界拒绝、读写失败返 null/false/-1 不穿透；截断 / 追加写走「同目录临时文件 → 关流 rename」原子提交。
2. `/home/user/Doubao/chats/38454122521460994/wt-w347/app/src/main/java/io/legado/app/App.kt`
   改（最小追加一处）：预热块 boot 调用构造 `AndroidPackDiskPort(appContext)`，`boot(..., disk = diskPort, ...)` 替换原 null；补一条 import；注释口径同步。未重构预热块、未动其它槽位。

未改：`PackDiskPort` 接口签名、`PackStore` / `PackInstaller` / `RangeDownloader` / `StorageGuard` / `PackVerifier` / `PackAssetSource` / `PackWiring` 任何 core 逻辑、契约单测断言。

## ② 端口接口逐方法语义（core 原件逐字）

接口文件：`core/src/main/java/io/legado/app/core/pack/PackDiskPort.kt`。

1. `exists(path: String): Boolean` — 路径是否在场文件（适配器含目录在场判定）。
2. `length(path: String): Long` — 在场文件字节数；缺件返 -1。
3. `openRead(path: String): InputStream?` — 打开只读字节流；缺件 / 失败返 null，调用方关流。
4. `openWrite(path: String): OutputStream?` — 打开截断写流；成功返流，失败返 null，关闭时落盘。
5. `openAppend(path: String): OutputStream?` — 打开追加写流（断点续传用）；失败返 null，关闭时追加落盘。
6. `delete(path: String): Boolean` — 删除文件或目录子树；不存在返 false，成功返 true。
7. `mkdir(path: String): Boolean` — 建目录（含父级）；已存在返 true，失败返 false。
8. `rename(from: String, to: String): Boolean` — 原子改名 / 移动：文件或目录整体从 from 挪到 to；失败返 false。
9. `children(dir: String): List<String>` — 目录下直接子项名列表（不含分隔符）；非目录返空表。
10. `freeBytes(): Long` — 分区剩余可用字节；取不到返 -1。

边界口径（接口 KDoc）：路径视为实现层内部相对标识，越权 / 目录穿越由生产实现拒绝并返 false；任何读写失败一律返 null / false / -1，不抛异常穿透。

## ③ core 消费点清单与缺它时的退化对比

`PackDiskPort` 在 core 的消费点（grep 命中 9 件，接口件本身除外）：

```
core/src/main/java/io/legado/app/core/bootstrap/CoreBootstrap.kt        boot 入参 disk
core/src/main/java/io/legado/app/core/pack/PackInstaller.kt            exists/delete/mkdir/rename/children/openRead/openWrite
core/src/main/java/io/legado/app/core/pack/PackStore.kt                delete/exists/openRead/openWrite
core/src/main/java/io/legado/app/core/pack/PackVerifier.kt             exists/length/delete/openRead
core/src/main/java/io/legado/app/core/pack/RangeDownloader.kt         length/openAppend
core/src/main/java/io/legado/app/core/pack/StorageGuard.kt              freeBytes
core/src/main/java/io/legado/app/core/pack/wire/PackAssetSource.kt     openRead/length/exists
core/src/main/java/io/legado/app/core/pack/wire/PackWiring.kt          build(disk=...) 装配透传
```

缺它（disk = null）时的退化：

- 读链路：`PackAssetSource.ownedMember` 见 disk 为 null 直接返 null，已装片正式目录读不到成员字节，等同未装片；查询回落内置源（P0 assets），不崩但已装片覆盖层不生效。
- 写链路：安装器 / 下载器 / 校验器 / 存储闸在 core 构造时需 disk 口；当前装配槽位 `PACK_RESOLVER` 经 `PackWiring.build(disk = disk)` 只透传给解析源，下载 / 安装器本身尚未在 boot 链构造（store=null 同批待后续切片）。本单把适配器 10 个方法备齐，写链路构造注入随该切片接上。

注入后：读链路可命中正式目录成员文件；写链路方法（openWrite/openAppend/rename/delete/mkdir/children/freeBytes）已按同一套私有目录口径落地，待装配即接。

## ④ 落盘路径与原子写做法

- 落盘路径：`applicationContext.filesDir/pack`（应用私有持久目录）。选型依据：仓内既有惯例——持久私有数据落 `filesDir`（`DefaultData.kt:91` books、`AppearanceStore.kt:28`、`ReadBookConfig.kt:146`），瞬态共享 / 临时件落 `cacheDir`（`AppWebDav.kt:126`、`LanBackupTransfer.kt`）；打包正式目录与已装索引需跨重启保留，跟 `filesDir` 惯例，未自创路径。根名 `pack` 与 core 侧 `PackLayout.ROOT` 同口径。
- 路径约束：归一化反斜杠 / 前导斜杠；`..` 段、空段、空路径拒绝；canonical 归一后必须仍在根目录之内，越界返 null，不落地。
- 原子写：`openWrite` / `openAppend` 在目标同目录备临时件 `<目标名>.tmp-<uuid>`（`AndroidPackDiskPort.kt:82`）；追加写先把旧字节拷进临时件再续尾（`:117`）；关流时 `flush` → 关闭 → `renameTo(target)` 提交（`:139`），改名失败清临时件（`:140`、`:143`）。同目录 rename 在同一文件系统上为原子操作；断电 / 崩溃只可能留下未改名临时件，正式文件要么完整存在、要么不存在。
- 目录自创建：写流 / 改名 / 建目录前按需 `mkdirs`，不等上层先建。
- 剩余空间：`root.usableSpace`，取不到返 -1（`:freeBytes`）。

## ⑤ grep 原文（提交前自查）

`AndroidPackDiskPort(` 命中（1 处构造点 + 1 处类声明）：

```
app/src/main/java/io/legado/app/App.kt:153:                    val diskPort = AndroidPackDiskPort(appContext)
app/src/main/java/io/legado/app/help/AndroidPackDiskPort.kt:27:class AndroidPackDiskPort(context: Context) : PackDiskPort {
```

`disk =` 实参行：

```
app/src/main/java/io/legado/app/App.kt:153:                    val diskPort = AndroidPackDiskPort(appContext)
app/src/main/java/io/legado/app/App.kt:157:                        disk = diskPort,
```

原子写临时文件 + rename 行号：

```
app/src/main/java/io/legado/app/help/AndroidPackDiskPort.kt:82:  val temp = File(target.parentFile, "${target.name}.$TMP_SUFFIX-${UUID.randomUUID()}")
app/src/main/java/io/legado/app/help/AndroidPackDiskPort.kt:117: FileOutputStream(temp, false).use { copy -> ... }   // 追加：旧字节拷入临时件
app/src/main/java/io/legado/app/help/AndroidPackDiskPort.kt:139: if (!temp.renameTo(target)) {
app/src/main/java/io/legado/app/help/AndroidPackDiskPort.kt:140:     temp.delete()
app/src/main/java/io/legado/app/help/AndroidPackDiskPort.kt:143: }.onFailure { temp.delete() }
```

纯度闸：`data_scripts/check-core-purity.py` rc=0，2606 个 core .kt 无平台 / androidx 与 ui 反向依赖；两件括号配平（braces/parens/brackets 差值均为 0）。

## ⑥ 接线三跳 `文件::符号`

1. 构造端口：`app/src/main/java/io/legado/app/App.kt::AndroidPackDiskPort(appContext)`（applicationContext 构造，随 App 存活；经 resolver 链被 `PackAssetSource.disk` 持有，不被 GC）。
2. 注入：`app/src/main/java/io/legado/app/App.kt::CoreBootstrap.boot(disk = diskPort, ...)`。
3. 透传 / 消费：`core/.../pack/wire/PackWiring.kt::build(..., disk = disk)` → `PackAssetSource(disk, index, builtin)`；写链路消费点见 ③ 清单。

## 「现在包数据会不会半写坏」一句结论

不会半写坏：索引与成员文件经临时件 + 同目录 rename 原子提交，崩溃断电只留未改名临时件、不产出半截正式文件；已装索引 `installed.json` 与正式目录成员落位前都不暴露给读取方，残留 `.part` / `.staging` 由安装器清理口径收口。

## 二阶三阶影响

- 二阶：打包域有了真机落盘根，后续接下载 / 安装器构造注入时无需再补磁盘抽象；临时件后缀 `tmp` 可被残留清理识别，与 `.part` / `.staging` 口径并列。
- 三阶：`freeBytes` 经 `StorageGuard` 供预检裁决，空间闸口不再按「未知空间」走兜底；正式目录可读后，已装片覆盖层与内置源两级供数在真机成立。
- 反向推演：未在 app 层造第二份打包抽象；适配器只实现 core 既有接口，未改 `PackStore` 等内核逻辑；core 仍零平台依赖，`java.io.File` 句柄只封在 app 适配器内。

## 反例 / 边界

- 路径越界：`..`、空段、绝对路径、canonical 逃逸均拒绝，返 null / false / -1，不抛穿透。
- 读失败：缺件 / 打不开返 null 或 -1，调用方回落内置源或记失败态。
- 写失败：临时件保留或清理，不污染目标；rename 失败不抛给 core。
- 目录缺失：写流 / 改名前自创建父级；`mkdir` 已存在返 true。
- 追加续传：旧字节拷入临时件后续尾，不覆盖丢旧；目标缺失时退化为截断写。
- 待 B 段：下载器 / 安装器 / 校验器在 boot 链的构造注入；`DeviceBudget` 生产者；临时件定期清理口径；写链路真机 / CI 联调。

## 认知成本

- 新读者入口：先读 `core/pack/PackDiskPort.kt` 接口与语义，再读 `app/help/AndroidPackDiskPort.kt` 看私有目录与原子写；`PackLayout.kt` 看相对路径拼装，`PackAssetSource.kt` 看读链路两级供数。
- 命名：`Android*Port` 后缀表 core 端口的平台生产实现，与 `AndroidPersistencePort` 体例一致；方法名与接口逐字对齐，无同义改名。
- 边界记录：本单打通磁盘口适配器 + boot 注入；安装 / 下载写链路的组装属后续切片，未在组合根堆下载职责，避免启动块变重。
