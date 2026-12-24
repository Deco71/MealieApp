// Book runtime: sidebar from toc.js (window.BOOK, BOOK_TOC), search over pages, headings and
// glossary terms, and code links. No dependencies.
// Pages include:  <script src="(../)toc.js"></script> <script src="(../)assets/book.js" defer></script>
(() => {
  const root = document.currentScript.src.replace(/assets\/book\.js.*$/, '');
  const here = location.href.replace(/[?#].*$/, '');
  const book = window.BOOK || { title: 'Docs' }, toc = window.BOOK_TOC || [];
  const esc = s => String(s).replace(/[&<>"]/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]));
  const slug = s => s.toLowerCase().replace(/[^a-z0-9]+/g, '-').replace(/^-|-$/g, '');

  // Code links: <a class="src" data-src="src/core.rs" data-sym="fn relayout(">relayout</a>
  // open the source viewer at the line containing data-sym (no line numbers to go stale).
  for (const a of document.querySelectorAll('a.src[data-src]')) {
    const q = new URLSearchParams({ f: a.dataset.src }); if (a.dataset.sym) q.set('s', a.dataset.sym);
    a.href = root + 'src.html?' + q; a.title = a.dataset.src + (a.dataset.sym ? '  ·  ' + a.dataset.sym : '');
  }

  const side = document.getElementById('side');
  if (side) {
    let h = `<a class="brand" href="${root}index.html">${esc(book.title)} <small>${esc(book.subtitle || 'book')}</small></a><input id="search" placeholder="Search pages, sections, terms…  ( / )" autocomplete="off"><div id="results"></div><div id="tocnav">`;
    for (const s of toc) {
      h += `<h4>${esc(s.section)}</h4>`;
      for (const p of s.pages) h += `<a href="${root + p.href}"${root + p.href === here ? ' class="here"' : ''}>${esc(p.title)}</a>`;
    }
    side.innerHTML = h + '</div>';
  }

  // Glossary files push { term, def, href, see } onto BOOK_GLOSSARY (def may contain HTML; href relative to doc/).
  const ready = Promise.all((window.BOOK_GLOSSARY_FILES || []).map(f => new Promise(r => { const s = document.createElement('script'); s.src = root + f; s.onload = s.onerror = r; document.head.appendChild(s); })));
  const glossary = () => window.BOOK_GLOSSARY || [];

  const input = document.getElementById('search'), out = document.getElementById('results'), nav = document.getElementById('tocnav');
  if (input) {
    const heads = [...document.querySelectorAll('main h2[id], main h3[id]')].map(e => ({ t: e.textContent, href: '#' + e.id, kind: 'section' }));
    const pages = toc.flatMap(s => s.pages.map(p => ({ t: p.title, href: root + p.href, kind: s.section })));
    input.addEventListener('input', async () => {
      await ready;
      const q = input.value.trim().toLowerCase();
      if (!q) { out.innerHTML = ''; nav.style.display = ''; return; }
      const terms = glossary().map(g => ({ t: g.term, href: root + 'glossary.html#' + slug(g.term), kind: 'term' }));
      const hits = [...pages, ...heads, ...terms].filter(x => x.t.toLowerCase().includes(q)).slice(0, 40);
      out.innerHTML = hits.map(x => `<a href="${x.href}">${esc(x.t)}<span class="kind">${esc(x.kind)}</span></a>`).join('') || '<div class="files">no match</div>';
      nav.style.display = 'none';
    });
    document.addEventListener('keydown', e => { if (e.key === '/' && document.activeElement !== input) { e.preventDefault(); input.focus(); } if (e.key === 'Escape') { input.value = ''; input.dispatchEvent(new Event('input')); } });
  }

  // Glossary page: A-Z index + definitions.
  const gl = document.getElementById('glossary');
  if (gl) ready.then(() => {
    const items = [...glossary()].sort((a, b) => a.term.localeCompare(b.term, 'en', { sensitivity: 'base' }));
    document.getElementById('az').innerHTML = [...new Set(items.map(g => g.term[0].toUpperCase()))].map(l => `<a href="#L-${l}">${l}</a>`).join('');
    let last = '', h = '';
    for (const g of items) {
      const l = g.term[0].toUpperCase(); if (l !== last) { h += `<h3 id="L-${l}">${l}</h3>`; last = l; }
      h += `<dt id="${slug(g.term)}">${esc(g.term)}<a class="anchor" href="#${slug(g.term)}">#</a></dt><dd>${g.def}${g.href ? ` <span class="see">→ <a href="${root + g.href}">${esc(g.see || 'details')}</a></span>` : ''}</dd>`;
    }
    gl.innerHTML = h;
    if (location.hash) document.getElementById(location.hash.slice(1))?.scrollIntoView();
  });
})();
