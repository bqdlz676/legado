# wip-SLIMGATE2 交付报告

- 工作树：`scratch/wt-slimgate2`，分支 `wip/SLIMGATE2`，基线 `a84aa87f9`（即 `wip/SLIMGATE` 头部）。
- 范围：收口上一单移出 `en_dict.tsv` 之后留下的清单残留与写回风险；只改清单与脚本，不动任何真实数据集文件。
- 自检口径：本单未跑任何本地编译（gradlew / gradle / javac / kotlinc 全禁）；只跑 `python3 -m json.tool` / `python3 -c` 导入校验、`python3 -m py_compile` 脚本语法自检、`bash -n` shell 语法检查。
- 远端推送：`git push origin HEAD:wip/SLIMGATE2`（HEAD sha 见文末第七节，push 后回填）。

## 一、`app/src/main/assets/data_manifest.json`：摘掉 DICT 域 `dict/en_dict.tsv` 条目

摘前核对：同域 `en_dict.bin` 条目存在且字段齐全（`path / domain / rows / bytes / sha256 / generator / snapshot / legacy_flat / has_source / source / confidence` 全部在位），bin 未随 tsv 一起摘。

### 1.1 条目本体（改前 → 改后）

改前（基线 `a84aa87f9`，141085–141101 行）：

```json
    {
      "path": "dict/en_dict.tsv",
      "domain": "DICT",
      "rows": 403672,
      "bytes": 39547150,
      "sha256": "a6672879976b646ee4f648ef4a59fea21e81537a69b6b8d6b73b4a60d253cf7c",
      "generator": "build-en-dict.py",
      "snapshot": null,
      "legacy_flat": false,
      "has_source": true,
      "source": "header",
      "confidence": {
        "high": 200078,
        "medium": 193266,
        "low": 10327
      }
    },
    {
      "path": "en_dict.bin",
```

改后：tsv 条目整段移除，bin 条目上提紧邻前一件：

```json
    {
      "path": "en_dict.bin",
```

bin 条目（改后 141085 行起）字段实况：

```json
{
  "path": "en_dict.bin",
  "domain": "DICT",
  "rows": null,
  "bytes": 32086240,
  "sha256": "8d6d0d4bdb5d403dfaf1d8f378e67bd49c1b3b5014d31f8b28fd8c541c74efa4",
  "generator": "build_dict.py",
  "snapshot": ["unihan-20261206", "dict-20261202"],
  "legacy_flat": true,
  "has_source": false,
  "source": null,
  "confidence": null
}
```

### 1.2 汇总桶联动（避免清单内部口径打架）

`data-manifest.py` 的 `summarize()` 按条目汇总 files / rows / bytes / confidence；条目摘掉后，顶层 `entryCount` 与 DICT 桶同步重算，残值与同域 `dict/char_means.tsv` 条目实况对齐（脚本实算复核，非手估）。

改前：

```json
  "entryCount": 10090,
  ...
    "DICT": {
      "label": "词典",
      "files": 15,
      "rows": 757151,
      "bytes": 128521764,
      "confidence": {
        "medium": 218332,
        "high": 293066,
        "low": 10327
      }
    },
```

改后：

```json
  "entryCount": 10089,
  ...
    "DICT": {
      "label": "词典",
      "files": 14,
      "rows": 353479,
      "bytes": 88974614,
      "confidence": {
        "medium": 25066,
        "high": 92988
      }
    },
```

说明：DICT 域除 tsv 外唯一带 confidence 分布的是 `dict/char_means.tsv`（medium 25066 / high 92988）；`low` 档全部来自被摘 tsv，残值为 0，按 `summarize()` 惯例不写零值键，故 `low` 键整体移除（清单内不存在值为 0 的 confidence 键先例）。

## 二、`app/src/main/assets/data_packs/manifest.json`：片 `p2-dict-02` 清空后整片移除

该片 `memberPaths` 原本只列 `dict/en_dict.tsv` 一件；tsv 摘掉后片内无任何其它成员（bin 一直在另一块片 `p2-en-dict` 内，未混入本片），按任务口径「片因此变空则整片移除」处理。

改前（68–78 行）：

```json
    {
      "packId": "p2-dict-02",
      "tier": "P2",
      "bytes": 10623472,
      "sha256": "89106c9718e9c2ace6ef559c002f0f8c4abd213c1fc88de61acb8fea350fea27",
      "memberPaths": [
        "dict/en_dict.tsv"
      ],
      "minCoreVersion": 1,
      "requires": []
    },
    {
      "packId": "p2-en-dict",
```

改后：空片整段移除，`p2-en-dict`（成员 `en_dict.bin`）原位保留：

```json
    {
      "packId": "p2-en-dict",
      "tier": "P2",
      "bytes": 10009517,
      "sha256": "4b88a975cc46559cb5d35435aac64b025bebe4cbb334e4530",
      "memberPaths": [
        "en_dict.bin"
      ],
      "minCoreVersion": 1,
      "requires": []
    },
```

交叉引用核查：`p2-dict-02` 这个 packId 在 `app/src/main/` 与 `data_scripts/` 内仅自身一处出现，无代码 / 配置按 id 引用，删片不留悬挂装配点。片数量 160 → 159。

## 三、脚本：tsv 生成 / 写出目标从 `assets/dict/` 改走 held 目录

### 3.1 `data_scripts/build-en-dict.py`（写出车道本体）

改前（常量区）：

```python
ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "app" / "src" / "main" / "assets"
BIN_PATH = ASSETS / "en_dict.bin"
OUT_TSV = ASSETS / "dict" / "en_dict.tsv"
```

改后：bin 仍读 assets（运行期只读 bin）；派生 tsv 落 held 目录，新增 `HELD` 常量：

```python
ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "app" / "src" / "main" / "assets"
# 已移出随包目录的派生 tsv 落位（SLIMGATE 口径）：刷新链重跑也只写 held，不回写 assets。
HELD = ROOT / "archive" / "assets-held-20261215"
BIN_PATH = ASSETS / "en_dict.bin"
OUT_TSV = HELD / "dict" / "en_dict.tsv"
```

文档串同步更新（改前 → 改后）：

- 改前首行：`"""落文 · 英文字库：``en_dict.bin`` 全量解码落地为 ``dict/en_dict.tsv``。`
- 改后首行：`"""落文 · 英文字库：``en_dict.bin`` 全量解码落地为 ``archive/assets-held-20261215/dict/en_dict.tsv``。`
- 改前口径段：`…已移出随包目录（archive/assets-held-20261215/），本脚本落表仅作审计 / 回填参考，不进 APK；若重新落表到 assets/dict/，出包前需再次移出。`
- 改后口径段：`…已移出随包目录（archive/assets-held-20261215/dict/），本脚本落表仅作审计 / 回填参考，不进 APK；默认产出即落在 held 目录，刷新链重跑不会回写 assets/dict/。`

### 3.2 `data_scripts/data-manifest.py`（生成器登记，摘掉不再进包的 tsv 映射）

改前（PATH_GENERATOR 词典段）：

```python
    # ---- 2026-12-03 波次新表：按产物落盘路径精确归属（脚本随数据入库，可回源重跑）----
    # 词典：英文字库解码落地 / 字头扩容追加档 / 旧库迁入派生表 / 典故抽取待办。
    "dict/en_dict.tsv": "build-en-dict.py",
    "dict/char_dict_cn.tsv": "build-char-cn-expand-20261202.py",
    "dict/char_dict_gap.tsv": "build-char-cn-expand-20261202.py",
    "dict/allusion_full.tsv": "import-legacy-luowen.py",
    "dict/allusion_delta.tsv": "import-legacy-luowen.py",
    "dict/char_dict_cn_short.tsv": "import-legacy-luowen.py",
```

改后：`en_dict.tsv` 连同上一单一并移出、清单已不收录的 `allusion_full.tsv` / `allusion_delta.tsv` 三条 stale 映射同步摘除，并补注释说明原因：

```python
    # ---- 2026-12-03 波次新表：按产物落盘路径精确归属（脚本随数据入库，可回源重跑）----
    # 词典：字头扩容追加档 / 旧库迁入派生表。
    # 为什么不登记 en_dict.tsv / allusion_full.tsv / allusion_delta.tsv：三件已随
    # SLIMGATE 移出随包目录（archive/assets-held-20261215/），不进 APK，清单也不再
    # 收录，生成器映射留着会被 --check 当成在包件反查，故同步摘掉。
    "dict/char_dict_cn.tsv": "build-char-cn-expand-20261202.py",
    "dict/char_dict_gap.tsv": "build-char-cn-expand-20261202.py",
    "dict/char_dict_cn_short.tsv": "import-legacy-luowen.py",
```

说明：`allusion_full.tsv` / `allusion_delta.tsv` 在上一单已落到 `archive/assets-held-20261215/_archive/dict/`，两份清单里本就检索不到；本次只是把注册表内对应的残留映射一并清掉，不触碰这两件真实资产。

### 3.3 `data_scripts/refresh-data.sh:159`（刷新链车道标注）

脚本本身不硬编码 tsv 输出路径，写出目标在 `build-en-dict.py`（见 3.1）；刷新链这一步保留调度，补注释标明产物落点，防止后续维护者误以为还写回 assets。

改前（159 行，无注释）：

```bash
run_step "英文字库解码（build-en-dict）"    "build-en-dict.py"              "no"
```

改后（159–161 行）：

```bash
# 英文字库解码：产物 en_dict.tsv 已随 SLIMGATE 移出随包目录，build-en-dict.py 默认落 held
# （archive/assets-held-20261215/dict/）；本步重跑不会把 tsv 写回 app/src/main/assets/dict/。
run_step "英文字库解码（build-en-dict）"    "build-en-dict.py"              "no"
```

## 四、自查自证（命令 + 输出，可复现）

工作树根目录：`/home/user/Doubao/chats/38454122521460994/legado/scratch/wt-slimgate2`

### 4.1 JSON 良构与导入校验

命令：

```bash
python3 -c "import json;json.load(open('app/src/main/assets/data_manifest.json'))"
python3 -c "import json;json.load(open('app/src/main/assets/data_packs/manifest.json'))"
python3 -m json.tool app/src/main/assets/data_manifest.json >/dev/null
python3 -m json.tool app/src/main/assets/data_packs/manifest.json >/dev/null
```

输出：四条均退出码 0（`OK data_manifest import` / `OK packs import` / `OK data_manifest json.tool` / `OK packs json.tool`）。

### 4.2 两份清单检索 `en_dict.tsv`（应为空）

命令：

```bash
grep -n "en_dict.tsv" app/src/main/assets/data_manifest.json app/src/main/assets/data_packs/manifest.json
```

输出：无命中行，`grep` 退出码 1（记录为 `EMPTY: no en_dict.tsv in manifests`）。

### 4.3 `en_dict.bin` 仍命中且条目字段齐全

命令：

```bash
grep -n "en_dict.bin" app/src/main/assets/data_manifest.json app/src/main/assets/data_packs/manifest.json
```

输出：

```
app/src/main/assets/data_manifest.json:141085:      "path": "en_dict.bin",
app/src/main/assets/data_packs/manifest.json:74:        "en_dict.bin"
```

字段齐全性脚本复核：`path / domain / rows / bytes / sha256 / generator / snapshot / legacy_flat / has_source / source / confidence` 十键全部在位（见 1.1 节 bin 条目实况）。

### 4.4 脚本语法自检

命令：

```bash
python3 -m py_compile data_scripts/data-manifest.py data_scripts/build-en-dict.py
bash -n data_scripts/refresh-data.sh
```

输出：`OK py_compile` / `OK bash -n`，退出码 0。

### 4.5 清单内部一致性复核（脚本实算）

- `entryCount` 10089 == `entries` 数组长度 10089。
- DICT 桶 `files` 14 == 条目数 14；`rows` 353479、`bytes` 88974614、`confidence` {medium 25066, high 92988} 与条目逐条求和一致。

### 4.6 真实资产未删侧证

```bash
git ls-tree -r --name-only a84aa87f9 | grep "assets-held-20261215/dict/en_dict.tsv"
# archive/assets-held-20261215/dict/en_dict.tsv
```

held 目录内的 tsv 仍在基线树中；本单未删除、未移动任何数据集文件。

## 五、refresh 重跑后 tsv 的落点说明

- 刷新链 `refresh-data.sh` 步骤「英文字库解码（build-en-dict）」调用 `data_scripts/build-en-dict.py`；脚本写出常量 `OUT_TSV` 现已指向 `archive/assets-held-20261215/dict/en_dict.tsv`（`ROOT` 相对仓库根）。
- 重跑链路：`run_step` → `python3 data_scripts/build-en-dict.py` → 读 `app/src/main/assets/en_dict.bin` 解码 → 写 `archive/assets-held-20261215/dict/en_dict.tsv`；脚本内 `OUT_TSV.parent.mkdir(parents=True, exist_ok=True)` 会按需创建 held/dict 目录。
- 不会再写回 `app/src/main/assets/dict/en_dict.tsv`：该路径在 `build-en-dict.py` 内已无任何引用；`data_scripts/` 下其余脚本检索不到第二处 en_dict.tsv 写出目标。
- 边界：`--check` 模式比对的对象随之变为 held 目录内既有 tsv；本单未实跑 `--check`（受部分检出工作树限制，held 件未落地到本地磁盘），留待云端 CI / 全量工作树复核。

## 六、跨模块遗留交接项（本单未动，登记给后续单）

1. `data_scripts/build-allusion.py:52/53` 仍把 `_todo_allusion_source.tsv` / `_todo_allusion_tone.tsv` 写到 `app/src/main/assets/dict/`；这两件与 `_todo_supplement_cn.tsv` 已在 held 目录。该脚本不在 `refresh-data.sh` 当前调度链内（链内是另一个 `build-allusion-lemma.py`），不构成本轮刷新写回车道，但下一轮治理字典脚本落位时应一并改指 held。
2. `data_scripts/data-manifest.py` 的 `PATH_GENERATOR` 内另有 7 条与当前清单不对应的历史映射（`map/modern/_index.json`、`map/water/_index.json`、`lexicon/dianzhang/_unresolved.tsv`、`lexicon/leishu/_unresolved.tsv`、`map/modern/world_shards/_index.tsv`、`map/modern/world_shards/_pending.tsv`、`people/person_events.json`），与本单 tsv 残留无关，未在本单清理；建议后续单按清单实况逐项核对去留。
3. 体检层（`DataHealthProbe` / `AssetResolver`）当前未接线；本单清掉清单残留后，接线时不会再把已移出的 `en_dict.tsv` 摊平成假 Missing。

## 七、推送记录

- 分支：`wip/SLIMGATE2`（远端新建）
- 推送命令：`git push origin HEAD:wip/SLIMGATE2`
- 代码 + 首版报告提交 HEAD sha：`7acf974f6b0c54c02435a9164b42ff0073eabe10`
- 远端 ref 核对：`git ls-remote origin wip/SLIMGATE2` 与本地 `git rev-parse HEAD` 一致。
- 本回填说明随 docs 后续提交落同分支；最终 HEAD 以 `refs/heads/wip/SLIMGATE2` 远端值为准。
