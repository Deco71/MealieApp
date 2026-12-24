#!/usr/bin/env python3
"""Doc gate: the book in doc/ must match the code.   python3 -I doc/tools/check.py

Configured by doc/book.json:
  {
    "sources":  ["src/**/*.rs", "web/*.js"],         # every matching file must belong to exactly one page
    "exclude":  ["web/vendor/*"],                     # optional
    "mentions": [                                     # optional: names that must appear on a page
      { "file": "src/ffi.rs", "pattern": "pub extern \\"C\\" fn (\\\\w+)", "page": "core/ffi.html", "what": "wasm export" }
    ]
  }
Fails when a page listed in doc/toc.js is missing; a source file belongs to no page (or two); a code link
(<a class="src" data-src=… data-sym=…>) names a missing file or a symbol not in it; an internal .html link
is broken; a required mention is missing; a glossary entry links to a missing page or a term is defined twice.
"""
import fnmatch, json, pathlib, re, sys

DOC = pathlib.Path(__file__).resolve().parents[1]
ROOT = DOC.parent
cfg = json.loads((DOC / "book.json").read_text(encoding="utf-8")) if (DOC / "book.json").is_file() else {}
errors = []
err = errors.append

sources = sorted({p for g in cfg.get("sources", []) for p in ROOT.glob(g) if p.is_file()})
sources = [p for p in sources if not any(fnmatch.fnmatch(p.relative_to(ROOT).as_posix(), x) for x in cfg.get("exclude", []))]

toc = re.sub(r"(?m)^\s*//.*$", "", (DOC / "toc.js").read_text(encoding="utf-8"))   # commented-out examples don't count
pages = re.findall(r"href:\s*'([^']+)'", toc)
for p in pages:
    if not (DOC / p).is_file():
        err(f"toc: page missing: doc/{p}")
covered = {}
for href, srcs in re.findall(r"href:\s*'([^']+)'[^}]*?src:\s*\[([^\]]*)\]", toc):
    for s in re.findall(r"'([^']+)'", srcs):
        covered.setdefault(s, []).append(href)
        if not (ROOT / s).is_file():
            err(f"toc: {href} lists missing source {s}")
for f in sources:
    rel = f.relative_to(ROOT).as_posix()
    n = len(covered.get(rel, []))
    if n != 1:
        err(f"coverage: {rel} belongs to {n} pages {covered.get(rel, [])} (exactly one; add it to a page's src in toc.js)")

cache = {}
def source(rel):
    if rel not in cache:
        p = ROOT / rel
        cache[rel] = p.read_text(encoding="utf-8", errors="replace") if p.is_file() else None
    return cache[rel]

unesc = lambda s: s.replace("&quot;", '"').replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")
links = 0
for html in sorted(DOC.rglob("*.html")):
    rel = html.relative_to(DOC).as_posix()
    if rel.startswith("tools/"):
        continue
    text = html.read_text(encoding="utf-8")
    for tag in re.findall(r"<a\b[^>]*class=\"src\"[^>]*>", text):
        f, s = re.search(r'data-src="([^"]+)"', tag), re.search(r'data-sym="([^"]*)"', tag)
        if not f:
            err(f"{rel}: code link without data-src: {tag}"); continue
        links += 1
        body = source(f.group(1))
        if body is None:
            err(f"{rel}: code link to missing file {f.group(1)}")
        elif s and s.group(1) and unesc(s.group(1)) not in body:
            err(f"{rel}: symbol not found in {f.group(1)}: {unesc(s.group(1))!r}")
    for href in re.findall(r'href="([^"#?]+\.html)(?:[#?][^"]*)?"', text):
        if not href.startswith(("http:", "https:")) and not (html.parent / href).resolve().is_file():
            err(f"{rel}: broken link {href}")

for m in cfg.get("mentions", []):
    body, page = source(m["file"]) or "", DOC / m["page"]
    ptext = page.read_text(encoding="utf-8") if page.is_file() else ""
    for name in sorted(set(re.findall(m["pattern"], body))):
        if name not in ptext:
            err(f"mentions: {m.get('what', 'item')} {name} ({m['file']}) is not documented in doc/{m['page']}")

terms = {}
for g in sorted((DOC / "glossary").glob("*.js")):
    text = g.read_text(encoding="utf-8")
    for href in re.findall(r"href:\s*'([^'#]+)", text):
        if not (DOC / href).is_file():
            err(f"glossary/{g.name}: link to missing page {href}")
    for t in re.findall(r"term:\s*'((?:[^'\\]|\\.)+)'", text):
        k = re.sub(r"[^a-z0-9]+", "-", t.lower()).strip("-")
        if k in terms:
            err(f"glossary: term {t!r} defined in both {terms[k]} and {g.name}")
        terms[k] = g.name

for e in errors:
    print("FAIL", e)
print(f"DOC GATE: {'FAIL' if errors else 'PASS'}  ({len(pages)} pages, {len(sources)} source files, {links} code links, {len(terms)} terms, {len(errors)} problems)")
sys.exit(1 if errors else 0)
