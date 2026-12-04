import importlib.util, os, sys
ROOT = "/home/user/Doubao/chats/38454122521460994/legado"
spec = importlib.util.spec_from_file_location(
    "r2", os.path.join(ROOT, "data_scripts/build-person-relation-r2.py"))
r2 = importlib.util.module_from_spec(spec)
spec.loader.exec_module(r2)
canon, alias, id2name, owner_canon = r2.load_roster()
anchors_all, pairs_all = {}, {}
for path in r2.iter_shards():
    a, p = r2.shard_events(path, canon, alias, id2name)
    for b, bn in a.items():
        anchors_all.setdefault(b, {}).update(bn)
    for k, v in p.items():
        pairs_all[k] = pairs_all.get(k, 0) + v
ranked = sorted(pairs_all.items(),
                key=lambda kv: (-kv[1], kv[0][0], kv[0][1]))[:50000]
main = []
for (na, nb), _ in ranked:
    bw = sorted(set(r2.books_for_name(anchors_all, na)) |
                set(r2.books_for_name(anchors_all, nb)))
    ev = []
    for book in bw:
        aa = anchors_all.get(book, {}).get(na, [])
        bb = anchors_all.get(book, {}).get(nb, [])
        e, amb = r2.probe_pair(book, na, nb, aa, bb, owner_canon)
        ev += e
    for e in ev:
        main.append((e["relation"], e["src"], e["tgt"], e["book"],
                     e["line"], e["confidence"], e["raw"]))
for m in main[:50]:
    print(m[0], m[1], "->", m[2], "|", m[3], m[4], m[5], "|", m[6][:36])
print("TOTAL", len(main))
