# 机制同步包（A → B，单向；2026-12-02）

用法：在 B 沙箱仓库根目录直接跑下面这一段。只从 `origin/wip/q549-q553-20261129` 取文件，不 merge、不 rebase、不动你的代码。
跑完会逐件打印 sha256 并和期望值比对，全 OK 才算同步完成。

```bash
cd <B沙箱仓库根>
git fetch origin wip/q549-q553-20261129

for f in \
  docs/落文-规矩总纲.md \
  data_scripts/check-data-contract.py \
  data_scripts/check-dispatch-ledger.py \
  data_scripts/check-gate-consistency.py \
  data_scripts/check-onboarding.py \
  data_scripts/check-unresolved-completeness.py \
  data_scripts/check-domain-ownership.py \
  docs/域/域清单-A.tsv \
  docs/域/域清单-B.tsv \
  docs/域/两线一致性核对-20261202.md
do
  mkdir -p "$(dirname "$f")"
  git show "origin/wip/q549-q553-20261129:$f" > "$f"
done

sha256sum docs/落文-规矩总纲.md \
  data_scripts/check-data-contract.py \
  data_scripts/check-dispatch-ledger.py \
  data_scripts/check-gate-consistency.py \
  data_scripts/check-onboarding.py \
  data_scripts/check-unresolved-completeness.py \
  docs/域/域清单-A.tsv docs/域/域清单-B.tsv docs/域/两线一致性核对-20261202.md
```

## 期望 sha256（对不上就是没同步成功）

- `b760ca320dd42722eb05bd1c21f3697199cc1692fc40d4fff6b1441fb4624663` · docs/落文-规矩总纲.md（836 行）
- `df9ca730034eba117fd8ed3a238458e00adbbc5dcd947341b0ce4847d019e1ce` · data_scripts/check-data-contract.py
- `6cfece76bb01475591de2be38ad4e10f6eccc9565e7b88648046110781244b0b` · data_scripts/check-dispatch-ledger.py
- `639599188249e9abd79b0d114ff10d9437e05aa517143ba8394ba3510739915e` · data_scripts/check-gate-consistency.py
- `39950d38f2291d2f79c6e2e191de2d1e2cf9db946502b857d61b6559ea11e3a2` · data_scripts/check-onboarding.py
- `8e1fec25dcdadffe332a43f24740d11c6fd5d5c6143a793e6693cc9348596050` · data_scripts/check-unresolved-completeness.py
- `ed5153da57b08284342ebb65ec612d2128c19dcfa02af92ec9038cf67dcc6ec1` · data_scripts/check-domain-ownership.py（域所有权闸）
- `6e75d10268ece762aa115cfa21503f95180296b244c641f4ec6610e12f8d0455` · docs/域/域清单-A.tsv
- `3515486c1d5c1b3a03946c94ac2b3650edc853258f7e33a8b3d8b1c5ff3969c8` · docs/域/域清单-B.tsv
- `1ef7aea3fb44176b94ce034b95bcc7a35d84f96eec37096e2e729ae73c501345` · docs/域/两线一致性核对-20261202.md

## 为什么只同步这 10 件

- 总纲是唯一机制源；你那侧 802 行、A 侧 836 行，差的 34 行正是「数据域归 A」「并行五律」「令牌分线保管」「两线地位平等」四块。不同步，你会继续按「数据归 B」产数据。
- 5 个 `check-*.py` 是已提交版本里唯一有实质差异的判据脚本（其余 98 个两线 sha 相同）。判据不同步，两边跑同一个闸会得出不同结论。
- 域所有权闸 `check-domain-ownership.py`：`--side B --staged` 查暂存区、`--side B --branch <A分支>` 查分支 diff，落不进 `域清单-B.tsv` 就 FAIL。这是把那两张纸变成机检的唯一办法。
- 两份域清单是「我能不能改这个文件」的唯一快速判据。注意：`域清单-B.tsv` 从同步完成起归你维护，A 不再改它。
- 一致性核对是你那三张人物表的验收书：361 个 id 零缺失、1096 行零同名冲突、90 条引用零越界，**数据不用重做**。

## 同步完成后的三条硬规矩

1. 你的提交前置：`sha256sum docs/落文-规矩总纲.md` 必须等于上面那串，否则先同步再写码。
2. 你不再写 `app/src/main/assets/**` 与 `data_scripts/` 下的产数据脚本；要新字段，写 `SCHEMA <文件> <列> <旧> → <新>` 给 A。
3. 你只需提交 `域清单-B.tsv` 里列出的路径；要用 `git add` 逐路径，不要 `git add -A`。
