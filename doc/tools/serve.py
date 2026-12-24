#!/usr/bin/env python3
"""Serve the repo root for the book (doc/) and its source viewer, without browser caching.
Usage: python3 -I doc/tools/serve.py [port=8769]   then open http://localhost:8769/doc/
Binds to 127.0.0.1 only (the repo may hold local, gitignored data)."""
import functools, http.server, pathlib, sys

ROOT = pathlib.Path(__file__).resolve().parents[2]

class NoCache(http.server.SimpleHTTPRequestHandler):
    def end_headers(self):
        self.send_header("Cache-Control", "no-store")
        super().end_headers()

port = int(sys.argv[1]) if len(sys.argv) > 1 else 8769
handler = functools.partial(NoCache, directory=str(ROOT))
print(f"book: http://localhost:{port}/doc/")
http.server.ThreadingHTTPServer(("127.0.0.1", port), handler).serve_forever()
