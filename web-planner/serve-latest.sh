#!/usr/bin/env bash
set -euo pipefail

REPO_DIR="/root/.gemini/antigravity/scratch/angler"
WEB_DIR="${REPO_DIR}/web-planner"
PORT="${1:-8093}"

echo "[sync] Checking for latest Angler Command commits..."
if git -C "$REPO_DIR" diff --quiet && git -C "$REPO_DIR" diff --cached --quiet; then
  git -C "$REPO_DIR" pull --ff-only origin main || echo "[sync] Warning: git pull failed, serving local copy."
else
  git -C "$REPO_DIR" fetch origin main || true
  echo "[sync] Local uncommitted changes present; fetched origin/main."
fi

echo "[serve] Starting Angler Command Desktop Trip Planner (no-cache) on http://127.0.0.1:${PORT}/"
exec python3 - "$PORT" "$WEB_DIR" << 'PY'
import sys
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer

port = int(sys.argv[1])
directory = sys.argv[2]

class NoCacheHandler(SimpleHTTPRequestHandler):
    def __init__(self, *args, **kwargs):
        super().__init__(*args, directory=directory, **kwargs)
    def do_GET(self):
        for h in ("If-Modified-Since", "If-None-Match"):
            if h in self.headers:
                del self.headers[h]
        super().do_GET()
    def end_headers(self):
        self.send_header("Cache-Control", "no-store, no-cache, must-revalidate, max-age=0")
        self.send_header("Pragma", "no-cache")
        super().end_headers()

ThreadingHTTPServer(("127.0.0.1", port), NoCacheHandler).serve_forever()
PY
