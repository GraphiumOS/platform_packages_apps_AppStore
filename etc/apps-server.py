#!/usr/bin/env python3
"""Zero-config LAN/HTTP AppStore repository server for GraphiumOS (GrapheneOS AppStore format).

Usage: python3 apps-server.py [repo-dir] [http-port]
Serves metadata.1.0.sjson and packages/<pkg>/<versionCode>/base.apk.br over HTTP with ETag
and Range (206 Partial Content) support, while answering UDP broadcast probes on port 48501.
"""

import hashlib
import http.server
import json
import os
import re
import socket
import socketserver
import sys
import threading

DIR = os.path.abspath(sys.argv[1] if len(sys.argv) > 1 else ".")
HTTP_PORT = int(sys.argv[2]) if len(sys.argv) > 2 else 8001
DISCOVERY_PORT = 48501


def read_repo_summary():
    sjson_path = os.path.join(DIR, "metadata.1.0.sjson")
    if not os.path.isfile(sjson_path):
        return None
    try:
        raw = open(sjson_path, "rb").read()
        data = json.loads(raw[:-102].decode("utf-8"))
        return int(data.get("time", 0)), len(data.get("packages", {}))
    except Exception:
        return None


def discovery():
    sock = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    sock.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    sock.bind(("", DISCOVERY_PORT))
    while True:
        data, addr = sock.recvfrom(1024)
        parts = data.decode(errors="replace").strip().split("\n")
        if not parts or parts[0] != "GRAPHIUM_APPS_DISCOVER":
            continue
        summary = read_repo_summary()
        if not summary:
            continue
        ts, count = summary
        reply = "\n".join([
            "GRAPHIUM_APPS_OFFER",
            f"port={HTTP_PORT}",
            f"timestamp={ts}",
            f"packages={count}",
        ]) + "\n"
        sock.sendto(reply.encode(), addr)
        device = parts[1] if len(parts) > 1 else "unknown"
        print(
            f"offered GraphiumOS AppStore repo ({count} apps, time={ts}) to {addr[0]} ({device})",
            flush=True,
        )


class RangeRepoHandler(http.server.SimpleHTTPRequestHandler):
    def __init__(self, *args, **kwargs):
        super().__init__(*args, directory=DIR, **kwargs)

    def send_head(self):
        path = self.translate_path(self.path)
        if not os.path.isfile(path):
            return super().send_head()

        st = os.stat(path)
        size = st.st_size
        etag = f'"{hashlib.sha256(f"{st.st_mtime_ns}:{size}".encode()).hexdigest()[:16]}"'

        if self.headers.get("If-None-Match") == etag:
            self.send_response(304)
            self.send_header("ETag", etag)
            self.end_headers()
            return None

        range_hdr = self.headers.get("Range")
        f = open(path, "rb")
        if range_hdr:
            m = re.match(r"bytes=(\d+)-(\d*)", range_hdr)
            if m:
                start = int(m.group(1))
                end = int(m.group(2)) if m.group(2) else size - 1
                if start < size:
                    end = min(end, size - 1)
                    length = end - start + 1
                    f.seek(start)
                    self.send_response(206)
                    self.send_header("Content-Type", self.guess_type(path))
                    self.send_header("Content-Range", f"bytes {start}-{end}/{size}")
                    self.send_header("Content-Length", str(length))
                    self.send_header("Accept-Ranges", "bytes")
                    self.send_header("ETag", etag)
                    self.end_headers()
                    return _BoundedFile(f, length)

        self.send_response(200)
        self.send_header("Content-Type", self.guess_type(path))
        self.send_header("Content-Length", str(size))
        self.send_header("Accept-Ranges", "bytes")
        self.send_header("ETag", etag)
        self.end_headers()
        return f


class _BoundedFile:
    def __init__(self, f, remaining):
        self._f = f
        self._rem = remaining

    def read(self, n=-1):
        if self._rem <= 0:
            return b""
        to_read = self._rem if (n < 0 or n > self._rem) else n
        chunk = self._f.read(to_read)
        self._rem -= len(chunk)
        return chunk

    def close(self):
        self._f.close()


if __name__ == "__main__":
    summary = read_repo_summary()
    if summary:
        print(f"GraphiumOS AppStore repo ready: {summary[1]} app(s), time={summary[0]}")
    threading.Thread(target=discovery, daemon=True).start()
    print(f"serving {DIR} on HTTP :{HTTP_PORT}, LAN discovery on UDP :{DISCOVERY_PORT}", flush=True)
    socketserver.ThreadingTCPServer.allow_reuse_address = True
    socketserver.ThreadingTCPServer(("", HTTP_PORT), RangeRepoHandler).serve_forever()
