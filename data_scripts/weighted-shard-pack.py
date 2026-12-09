#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""weighted-shard-pack.py — 按历史耗时画像把测试类贪心装箱到 N 片（LPT）。

用途（2026-12-09 CI 提速第二批，方案 4）：
  旧 discover 把净化后的类按排序后 round-robin 切片（idx % N），只平衡"类数"，
  不平衡"执行耗时"。历史 run 48226737315 app 6 片墙钟 8:55–10:46，长尾片就是
  整轮 app 车道的墙钟上界。本脚本读 manifest.json 里的 `shard_classes`（净化后
  全集，口径与 emit-shard-lists.py 一致，本脚本不做任何增减），按画像权重做
  Longest-Processing-Time-first 贪心装箱：

    1. 类按 (权重降序, FQCN 升序) 排序；
    2. 依次把类放进当前总权重最小的片（平局取最小编号片，保证确定性可复现）。

画像缺失时权重记 0：此时退化为按 FQCN 排序的 round-robin 均衡（每来一个类放最
空片），与旧口径的守恒断言一致，不会漏类/重类。

守恒与不重叠（防假绿，两道硬断言）：
  - 各片并集必须 == 净化后全集；
  - 任意两片不得有交集；
  - 净化后全集非空时不允许出现空片。

用法：
  CI discover：
    python3 data_scripts/emit-shard-lists.py --from-build --out-dir .
    python3 data_scripts/weighted-shard-pack.py --manifest manifest.json \
        --shards 6 --profile data_scripts/test-time-profile.json --out-dir .
  无画像回放：
    python3 data_scripts/weighted-shard-pack.py --manifest manifest.json --shards 6
退出码：0 成功；1 守恒/不重叠断言失败或全集为空；2 参数/IO 异常。
"""
import argparse
import json
import sys
from pathlib import Path


def load_profile(path: Path):
    """读耗时画像 {fqcn: 秒}。文件不存在或损坏返回空字典（调用方按 0 权重兜底）。"""
    if not path.is_file():
        return {}
    try:
        data = json.loads(path.read_text(encoding='utf-8'))
    except (json.JSONDecodeError, OSError) as exc:
        print(f'::warning::画像 {path} 读取失败（{exc}），按无画像 round-robin 兜底',
              file=sys.stderr)
        return {}
    profile = {}
    for fqcn, secs in data.items():
        try:
            v = float(secs)
        except (TypeError, ValueError):
            continue
        if v >= 0:
            profile[fqcn] = v
    return profile


def pack(classes, weights, n: int):
    """LPT 贪心装箱。返回 (shards, totals)；shards 为 FQCN 列表的列表（未排序）。"""
    bins = [[] for _ in range(n)]
    totals = [0.0] * n
    # 权重降序、FQCN 升序：同权重类的落盘顺序确定，CI 回放结果可逐字节对齐。
    ordered = sorted(classes, key=lambda c: (-weights.get(c, 0.0), c))
    for cls in ordered:
        w = weights.get(cls, 0.0)
        # 最轻片；权重平局再按类数均衡（无画像退化为按片内类数 round-robin），
        # 最后平局取最小编号（min 稳定遍历顺序天然满足）。
        target = min(range(n), key=lambda i: (totals[i], len(bins[i]), i))
        bins[target].append(cls)
        totals[target] += w
    return bins, totals


def main(argv=None):
    ap = argparse.ArgumentParser(description='按耗时画像贪心装箱测试类到 N 片')
    ap.add_argument('--manifest', required=True, help='emit-shard-lists.py 产出的 manifest.json')
    ap.add_argument('--shards', type=int, default=6, help='分片数（默认 6）')
    ap.add_argument('--profile', help='build-time-profile.py 产出的耗时画像 JSON（可缺省）')
    ap.add_argument('--out-dir', default='.', help='shard-N.txt 输出目录')
    args = ap.parse_args(argv)

    if args.shards < 1:
        ap.error('--shards 必须 ≥ 1')

    manifest_path = Path(args.manifest)
    try:
        manifest = json.loads(manifest_path.read_text(encoding='utf-8'))
    except (OSError, json.JSONDecodeError) as exc:
        print(f'::error::manifest 读取失败: {exc}', file=sys.stderr)
        return 2

    kept = sorted(manifest.get('shard_classes') or [])
    if not kept:
        raise SystemExit('::error::manifest.shard_classes 为空，拒绝生成空分片')

    weights = load_profile(Path(args.profile)) if args.profile else {}
    missing = sum(1 for c in kept if c not in weights)
    if missing:
        print(f'::notice::画像覆盖 {len(kept) - missing}/{len(kept)} 类，'
              f'{missing} 类按 0 权重兜底')

    bins, totals = pack(kept, weights, args.shards)

    # 守恒断言：并集 == 全集。
    union = set().union(*map(set, bins)) if bins else set()
    if union != set(kept):
        raise SystemExit('::error::分片并集 != 净化后全量清单（漏类或重类）')
    # 不重叠断言：两两交集必须为空。
    for a in range(args.shards):
        for b in range(a + 1, args.shards):
            overlap = set(bins[a]) & set(bins[b])
            if overlap:
                raise SystemExit(f'::error::分片 {a + 1} 与 {b + 1} 重叠: {sorted(overlap)[:5]}')
    # 非空断言：全集非空时不允许空片。
    empty = [i + 1 for i, b in enumerate(bins) if not b]
    if empty:
        raise SystemExit(f'::error::空分片: {empty}')

    out_dir = Path(args.out_dir)
    out_dir.mkdir(parents=True, exist_ok=True)
    # 清理上一版残留的多余分片清单（emit 脚本默认 4 路，本装箱可能是 6 路），
    # 避免旧 shard-5/6.txt 或旧编号片段被 download-artifact 一并带走。
    for stale in out_dir.glob('shard-*.txt'):
        stale.unlink()
    for idx, shard in enumerate(bins, start=1):
        shard.sort()
        (out_dir / f'shard-{idx}.txt').write_text(
            '\n'.join(shard) + '\n', encoding='utf-8')

    manifest['shard_count'] = args.shards
    manifest['shard_weights'] = [round(t, 3) for t in totals]
    manifest['sharding'] = 'lpt-profile' if weights else 'round-robin-fallback'
    manifest_path.write_text(
        json.dumps(manifest, ensure_ascii=False, indent=1) + '\n', encoding='utf-8')

    counts = [len(b) for b in bins]
    print(f'装箱完成：{len(kept)} 类 → {args.shards} 片，'
          f'各片类数={counts}，各片画像权重(秒)={[round(t, 2) for t in totals]}')
    if weights:
        print(f'最长片画像权重={max(totals):.2f}s，'
              f'最短片={min(totals):.2f}s，不均衡比={max(totals) / min(totals):.2f}'
              if min(totals) > 0 else '::notice::存在 0 权重片，比值不可比')
    return 0


if __name__ == '__main__':
    sys.exit(main())
