# Rules for coding agents

## Docs stay current (same change, not later)

`doc/` is the maintainer book: what the code does today. Start at `doc/index.html`.
`docs/ARCHITECTURE.md` records goals and decisions, including things not built yet.

- Every source file belongs to exactly one page of `doc/` (`src` in `doc/toc.js`). New file: add it and document it.
- Code links name a symbol, not a line: `<a class="src" data-src="path" data-sym="fun name(">…</a>`. Renaming a symbol means updating its links.
- Changed behaviour, API calls, models, routes, message formats or stored keys: update the page and the glossary (`doc/glossary/*.js`) in the same commit. The names that must be described are listed in `doc/book.json`.
- Fixed something from `doc/work/known-issues.html`: remove it there, and the gotcha on its page.
- New pages follow `doc/tools/TEMPLATE.html`: the short version first, depth folded.
- `python3 -I doc/tools/check.py` must print `DOC GATE: PASS` before committing.
