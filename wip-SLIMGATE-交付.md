# wip-SLIMGATE 交付报告

- 工作树：`scratch/wt-slimgate`，分支 `wip/SLIMGATE`，父提交 `43ebc9abd8c7e6710a385e81419e880786f89b12`。
- 规格回源：`docs/落文-规格切片/切片-21-架构层.md` §5「内置体积（dex+so+assets+res 内置部分）≤25MB」（DoD③）。
- 自检口径：本单未跑任何本地编译（gradlew/gradle/javac/kotlinc 全禁）；只跑 python3 脚本自检与 YAML 解析。

## 一、移出随包文件清单（每件附运行期无读取点检索证据）

检索命令口径：`git grep -n -F '<文件名>' 43ebc9abd -- app/src/main/java core/src/main modules`；目录枚举侧证见本节末。

1. `app/src/main/assets/dict/en_dict.tsv` — 39,547,150 B（37.72 MiB）
   - 无读取点证据：`en_dict.tsv` 在运行期源码 0 命中。
   - 同词典运行期只读 bin：`app/src/main/java/io/legado/app/help/EnDict.kt:30` `CompactDict.open(context.applicationContext, "en_dict.bin")`；`en_dict.bin` 保留（blob `c783d4ed…`）。
   - 派生关系：`data_scripts/build-en-dict.py` 文档串自述 tsv 是 `en_dict.bin` 全量解码落地；脚本读取 bin、输出 tsv 的路径未改，仍可从 bin 重建 tsv。
   - 落位：`archive/assets-held-20261215/dict/en_dict.tsv`。

2. `app/src/main/assets/_archive/dict/allusion_full.tsv` — 4,309,389 B（4.11 MiB）
   - 无读取点证据：basename `allusion_full.tsv` 0 命中；`_archive/` 路径前缀在运行期源码 0 命中（源码里命中的 `unsupport_archivefile_entry` 是 zip 书档字符串资源，与本目录无关）。
   - 落位：`archive/assets-held-20261215/_archive/dict/allusion_full.tsv`。

3. `app/src/main/assets/dict/_todo_allusion_source.tsv` — 505,646 B（0.48 MiB）
   - 无读取点证据：basename 0 命中；`_todo_` 前缀在运行期源码 0 命中。
   - 落位：`archive/assets-held-20261215/dict/_todo_allusion_source.tsv`。

4. `app/src/main/assets/_archive/dict/allusion_delta.tsv` — 134,844 B（0.13 MiB）
   - 无读取点证据：同 allusion_full。
   - 落位：`archive/assets-held-20261215/_archive/dict/allusion_delta.tsv`。

5. `app/src/main/assets/dict/_todo_supplement_cn.tsv` — 38,968 B（0.04 MiB）
   - 无读取点证据：同 `_todo_allusion_source.tsv`。
   - 落位：`archive/assets-held-20261215/dict/_todo_supplement_cn.tsv`。

6. `app/src/main/assets/_archive/map/events.json` — 3,444 B（0.003 MiB）
   - 无读取点证据：`events.json` 通用命中均为 `topics/.../events.json`、`person_events.json`、`events.jsonl`，无 `_archive/map/events.json` 路径引用。
   - 落位：`archive/assets-held-20261215/_archive/map/events.json`。

7. `app/src/main/assets/dict/_todo_allusion_tone.tsv` — 9,747 B（0.009 MiB）
   - 无读取点证据：同 `_todo_allusion_source.tsv`。
   - 落位：`archive/assets-held-20261215/dict/_todo_allusion_tone.tsv`。

- 合计移出：**44,549,188 B（42.49 MiB）**。
- 目录枚举侧证：运行期 `assets.list(...)` 只用于 `books`（`DefaultData.kt:100`、`ExploreDataSource.kt:92/93/126/164`）、`bg`（`BgTextConfigDialog.kt:344`）、fonts 目录（`AndroidFontSource.kt:20`）、`web/help/md`（`McpToolServer.kt:111`）；`dict/` 与 `_archive/` 从不被枚举，不存在通配/ glob 读取。

## 二、查实有读取点、按规则停手保留未动

- `app/src/main/assets/data_manifest.json` — 4,361,169 B（4.16 MiB）。
  - `core/src/main/java/io/legado/app/core/data/source/ManifestCatalog.kt:73` `const val MANIFEST_PATH: String = "data_manifest.json"`；`:79` `load(source)` 经 `source.open(MANIFEST_PATH)` 读清单建索引。
  - `core/src/main/java/io/legado/app/core/data/source/ManifestIndex.kt:25` 同样 `source.open(ManifestCatalog.MANIFEST_PATH)`。
  - 装配链：`core/.../pack/wire/PackWiring.kt:52` `ManifestCatalog.load(source)` ← `app/.../help/data/DataAssets.kt:66` 与 `core/.../bootstrap/CoreBootstrap.kt:179`；`ManifestIndex.entriesByDomain(source)` ← `core/.../health/DataHealthProbe.kt:58`。
  - 结论：启动链上的真实读取点，按「查出一处真实读取点即停手」规则未删；其体积治理（裁剪清单条目或转按需下载）另立单处理。

## 三、门禁改动（棘轮：只许降不许升）

- 新增基线文件 `data_scripts/apk-budget-baseline.json`
  - `target_budget_bytes` = 26,214,400（25 MiB，目标值；本阶段不据此判失败）。
  - `apk.debug` = 169,687,505 B（2026-12-15 实测 debug APK）。
  - `built_in`：86.8 MiB 近似（assets 84.7 MiB / res 2.1 MiB），仅作跟踪参考。
  - `ratchet_epsilon_bytes` = 65,536（zip 对齐 / 签名时间戳等元数据漂移容差）。
- 改造 `data_scripts/check-apk-budget.py`
  - 判定从「≤25 MiB 预算」改为「对照基线棘轮」：高于基线 + 容差 → `FAIL(RATCHET_REGRESSED)`，退出码 1；低于基线 → `PASS(BELOW_BASELINE)` 并提示更新基线；容差内 → `PASS(WITHIN_EPSILON)`；基线缺该变体 → `PASS(NO_BASELINE)` 首见放行并提示补登。
  - 25 MiB 只打印差距（距目标还差 / 超出目标多少 MiB），**未提前切硬闸**；等内置真正 ≤25 MiB 再切。
  - 四态退出码保留：0 PASS / 1 FAIL / 2 EMPTY / 3 ENV。
  - 纯标准库 + 读基线 JSON + `stat` APK；不依赖 gradle 产物之外的东西。`--selftest` 夹具覆盖：低于基线过 / 高于基线红 / 缺变体放行 / 缺件 ENV / 容差边界 ±1B。
- `.github/workflows/package.yml`
  - 三个出包 job（`build-shard` / `build-release` / `build-baseline`）的 budget measure 步与 report 步移除 `continue-on-error`。
  - report 步仅在 rc=1（棘轮回涨）阻断出包链；EMPTY / ENV 按旧四态口径不记失败；step summary 结论文案改为棘轮口径。
- `data_scripts/build-en-dict.py`：仅补注释口径（tsv 不随包，落表仅作审计 / 回填参考）；读 bin、写 tsv 的逻辑未变。

## 四、移出后内置体积估算

- 移出随包资产 44,549,188 B（42.49 MiB），全部落在打包口径内（`dict/` + `_archive/`；不在已被打包视图排除的 books / map / people / `_unresolved` 之列）。
- 内置部分估算：86.8 MiB − 42.49 MiB ≈ **44.31 MiB**，仍高于 25 MiB 目标。
- debug APK 估算：161.83 MiB − 42.49 MiB ≈ **119.34 MiB**；tsv / json 经 zip 压缩，实际降幅以 CI 实测为准。棘轮基线待下一轮绿灯包出齐后更新为新实测值。

## 五、未做 / 遗留交接

- `_unresolved/` 整目录：已由 `app/build.gradle:90` `ignoreAssetsPattern` 与 `preparePackagedAssets` Sync 视图（`:371` exclude `_unresolved/**`）排除出包，本单不重复处理。
- release APK 无基线实测值：脚本按 `NO_BASELINE` 首见放行，待 release 出包后补登基线条目。
- `data_scripts/refresh-data.sh:159` 数据刷新车道会重跑 `build-en-dict.py` 把 tsv 落回 `assets/dict/`；该车道重跑后需再次移出，后续单可把脚本输出改到 held 目录。
- `data_scripts/data-manifest.py:126` 仍登记 `dict/en_dict.tsv` 生成器；随清单治理单同步调整。
- 本单未改 minify / ABI / 打包链配置；减重只做「文件不该在包里」这一件事。

## 六、提交与推送

- 代码提交：`80b79e1f2de8e982faccde95f7a1868e7039db01`（父 `43ebc9abd8c7e6710a385e81419e880786f89b12`）。
- 推送：`git push origin HEAD:wip/SLIMGATE` 单次；push 后远端 HEAD 与本地 HEAD 一致。
