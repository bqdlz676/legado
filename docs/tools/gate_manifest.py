#!/usr/bin/env python3
"""为「本机判定站」生成增量清单：只列本机缺的/变了的文件，并给出可直接下载的 raw 地址。

为什么这样做（而不是每轮传整棵树）：
实测本机到 GitHub 的直连只有 42KB/s，走 hk.gh-proxy 才到 3.9MB/s 的瞬时、稳态几百 KB。
整棵树 6 亿字节级，每轮传一次等于每轮等半小时；而一轮真正的改动往往只有十几到几十个文件。
raw 单文件下载是通的（1.4KB 的 README 0.9 秒回来），所以按文件清单逐个取，一轮是秒级。

用法：
  python3 docs/tools/gate_manifest.py --base <本机现有树对应的 sha> --ref main \
      --out docs/研究/接线/工作区/manifest.json --proxy https://hk.gh-proxy.com/

输出 JSON 结构：
{
  "ref": "<sha>", "base": "<sha>",
  "proxy": "<前缀，可为空>",
  "files": [{"path": "...", "sha": "<blob>", "bytes": 1234, "url": "..."}],
  "deleted": ["..."],
  "count": N, "total_bytes": X
}
本机侧只需：按 files 逐个 curl 下载并覆盖原文件、按 deleted 删除；随后记录 ref 作为新一轮的 base。
"""
import subprocess, sys, json, argparse, os


def sh(*a):
    r = subprocess.run(['git'] + list(a), capture_output=True)
    if r.returncode:
        sys.stderr.write(r.stderr.decode())
        sys.exit(2)
    return r.stdout.decode()


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--base', required=True, help='本机现有树对应的 commit')
    ap.add_argument('--ref', default='main')
    ap.add_argument('--out', required=True)
    ap.add_argument('--proxy', default='', help='如 https://hk.gh-proxy.com/（会拼在 raw 地址前）')
    a = ap.parse_args()

    ref_sha = sh('rev-parse', a.ref).strip()
    base_sha = sh('rev-parse', a.base).strip()
    if base_sha == ref_sha:
        payload = {'ref': ref_sha, 'base': base_sha, 'proxy': a.proxy, 'files': [], 'deleted': [], 'count': 0, 'total_bytes': 0}
        json.dump(payload, open(a.out, 'w'), ensure_ascii=False, indent=1)
        print('no change')
        return 0

    # 差异按三点比较（base 是本机树，ref 是目标），只取 blob 变化
    raw = sh('diff', '--raw', '--no-abbrev', base_sha, ref_sha)
    files, deleted = [], []
    for line in raw.splitlines():
        parts = line.split('\t')
        meta = parts[0].split()
        if len(parts) < 2:
            continue
        old_mode, new_mode = meta[0], meta[1]
        new_sha, status = meta[2], meta[-1] if len(meta) > 2 else 'M'
        path = parts[-1]
        if status.startswith('D') or new_mode == '000000':
            deleted.append(path)
            continue
        if not (path.endswith('.kt') or path.endswith('.kts') or path.endswith('.xml') or
                path.endswith('.properties') or path.endswith('.json') or path.endswith('.md') or
                path.endswith('.gradle') or path.endswith('.py') or path.endswith('.txt') or
                path.endswith('.yml') or path.endswith('.pro')):
            continue  # 二进制/资源大件不进清单，需要时单独传
        size = int(sh('cat-file', '-s', new_sha).strip())
        url = f'https://raw.githubusercontent.com/bqdlz676/legado/{ref_sha}/{path}'
        if a.proxy:
            url = a.proxy.rstrip('/') + '/' + url
        files.append({'path': path, 'sha': new_sha, 'bytes': size, 'url': url})

    payload = {
        'ref': ref_sha, 'base': base_sha, 'proxy': a.proxy,
        'files': files, 'deleted': deleted,
        'count': len(files), 'total_bytes': sum(f['bytes'] for f in files),
    }
    with open(a.out, 'w') as fh:
        json.dump(payload, fh, ensure_ascii=False, indent=1)
    print(f'ref={ref_sha[:9]} base={base_sha[:9]} files={len(files)} deleted={len(deleted)} bytes={payload["total_bytes"]}')
    return 0


if __name__ == '__main__':
    sys.exit(main())
