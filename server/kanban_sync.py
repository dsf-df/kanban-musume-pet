#!/usr/bin/env python3
"""看板娘 cloud sync: stores one opaque, client-side encrypted blob per backup id. No accounts.

The app derives  id = sha256(raw sync code)  and encrypts with AES-256-GCM under a key derived from the code
(HKDF-SHA256), so this server only ever sees ciphertext and a hash. Python 3 standard library only.

  GET    /kanban/api/health
  PUT    /kanban/api/backup/<64 hex id>   body: blob (<= 1 MiB, must start with b"KB1")
  GET    /kanban/api/backup/<id>          -> blob, or 404
  DELETE /kanban/api/backup/<id>          -> {"ok": true, "deleted": bool}
"""
import json, os, re, sys, threading, time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

DATA = os.environ.get("KANBAN_SYNC_DIR", "/var/lib/kanban-sync")
HOST = os.environ.get("KANBAN_SYNC_HOST", "127.0.0.1")
PORT = int(os.environ.get("KANBAN_SYNC_PORT", "8791"))
MAX_BLOB = 1024 * 1024
MAX_FILES = int(os.environ.get("KANBAN_SYNC_MAX_FILES", "20000"))
ID_RE = re.compile(r"^/kanban/api/backup/([0-9a-f]{64})$")
# per-IP limits: (requests, window seconds)
LIMITS = {"write": (30, 600), "read": (120, 600)}
_hits = {}
_lock = threading.Lock()


def allow(ip, kind):
    n, win = LIMITS[kind]
    now = time.time()
    with _lock:
        if len(_hits) > 50000:
            _hits.clear()
        q = [t for t in _hits.get((ip, kind), []) if now - t < win]
        if len(q) >= n:
            _hits[(ip, kind)] = q
            return False
        q.append(now)
        _hits[(ip, kind)] = q
        return True


class H(BaseHTTPRequestHandler):
    server_version = "kanban-sync/1"
    sys_version = ""

    def log_message(self, fmt, *a):  # no ids, no IPs in logs
        pass

    def ip(self):
        return (self.headers.get("CF-Connecting-IP") or self.headers.get("X-Real-IP") or self.client_address[0])[:64]

    def send(self, code, obj=None, body=None, ctype="application/json"):
        data = body if body is not None else json.dumps(obj or {}).encode()
        self.send_response(code)
        self.send_header("Content-Type", ctype)
        self.send_header("Content-Length", str(len(data)))
        self.send_header("Cache-Control", "no-store")
        self.send_header("X-Content-Type-Options", "nosniff")
        self.end_headers()
        self.wfile.write(data)

    def path_id(self):
        m = ID_RE.match(self.path.split("?", 1)[0])
        return m.group(1) if m else None

    def file(self, bid):
        return os.path.join(DATA, bid[:2], bid + ".bin")

    def do_GET(self):
        p = self.path.split("?", 1)[0]
        if p == "/kanban/api/health":
            return self.send(200, {"ok": True, "service": "kanban-sync", "max_bytes": MAX_BLOB})
        bid = self.path_id()
        if not bid:
            return self.send(404, {"ok": False, "error": "not found"})
        if not allow(self.ip(), "read"):
            return self.send(429, {"ok": False, "error": "rate limited"})
        try:
            with open(self.file(bid), "rb") as f:
                data = f.read()
        except FileNotFoundError:
            return self.send(404, {"ok": False, "error": "no backup"})
        self.send(200, body=data, ctype="application/octet-stream")

    def do_PUT(self):
        bid = self.path_id()
        if not bid:
            return self.send(404, {"ok": False, "error": "not found"})
        if not allow(self.ip(), "write"):
            return self.send(429, {"ok": False, "error": "rate limited"})
        try:
            n = int(self.headers.get("Content-Length", "-1"))
        except ValueError:
            n = -1
        if n <= 0 or n > MAX_BLOB:
            return self.send(413, {"ok": False, "error": "body must be 1..%d bytes" % MAX_BLOB})
        data = self.rfile.read(n)
        if len(data) != n or not data.startswith(b"KB1") or n < 3 + 12 + 16:
            return self.send(400, {"ok": False, "error": "not an encrypted backup"})
        path = self.file(bid)
        if not os.path.exists(path):
            count = sum(len(fs) for _, _, fs in os.walk(DATA))
            if count >= MAX_FILES:
                return self.send(507, {"ok": False, "error": "server full"})
        os.makedirs(os.path.dirname(path), mode=0o700, exist_ok=True)
        tmp = path + ".tmp%d" % threading.get_ident()
        with open(tmp, "wb") as f:
            f.write(data)
        os.replace(tmp, path)
        self.send(200, {"ok": True, "bytes": n, "updated": int(time.time())})

    def do_DELETE(self):
        bid = self.path_id()
        if not bid:
            return self.send(404, {"ok": False, "error": "not found"})
        if not allow(self.ip(), "write"):
            return self.send(429, {"ok": False, "error": "rate limited"})
        try:
            os.remove(self.file(bid))
            deleted = True
        except FileNotFoundError:
            deleted = False
        self.send(200, {"ok": True, "deleted": deleted})

    def do_POST(self):
        self.send(405, {"ok": False, "error": "use PUT"})


def main():
    os.makedirs(DATA, mode=0o700, exist_ok=True)
    srv = ThreadingHTTPServer((HOST, PORT), H)
    srv.daemon_threads = True
    print("kanban-sync on %s:%d data=%s" % (HOST, PORT, DATA), file=sys.stderr, flush=True)
    srv.serve_forever()


if __name__ == "__main__":
    main()
