#!/usr/bin/env python3
"""
Glass tuner: sliders for the navbar's and the liquid glass's constants, written straight into the Kotlin source,
with a button that reinstalls the app each time.

    python3 tools/glass-tuner/server.py            # then open http://127.0.0.1:8765

* Every `const val X = 1.5f`, `val X = 8.dp` ... in FILES is a parameter. The page lists them, grouped, with a slider each.
* "Aplicar y reinstalar" writes the values into the files and runs `./gradlew :app:installDevDebug` on DEVICE.
* "Restablecer" puts every parameter back to its value in the last commit (HEAD). Only these parameter lines are touched,
  never the rest of a file, so edits elsewhere in the same files are safe.
Nothing leaves this machine: the server listens on 127.0.0.1 only.
"""
import json
import os
import re
import subprocess
import sys
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from params_es import INFO  # noqa: E402

ROOT = Path(__file__).resolve().parents[2]
HERE = Path(__file__).resolve().parent
UI = "app/src/main/java/com/music/bitchord/ui/components/"
FILES = [
    UI + "floatingtabbar/GlassSelectionPill.kt",
    UI + "floatingtabbar/FloatingTabBar.kt",
    UI + "GlassNavBar.kt",
    UI + "FloatingBottomBar.kt",
    UI + "LiquidGlass.kt",
]
DEVICE = os.environ.get("DEVICE", "RFCY21KREVF")
PORT = int(os.environ.get("PORT", "8765"))

LINE = re.compile(
    r"^(?P<head>\s*(?:private |internal )?(?:const )?val (?P<name>[A-Z][A-Z0-9_]+)(?:\s*:\s*[\w.]+)?\s*=\s*)"
    r"(?P<num>-?\d+(?:\.\d+)?)(?P<suf>f|L|\.dp|\.sp)?(?P<tail>\s*(?://.*)?)$"
)

# Names, in order, mapped to a group. First match wins.
GROUPS = [
    (r"^(TRAVEL_|LIFT_|MATERIAL_|APPROACH_|ARRIVE_|HANDOVER_|GLASS_RETURN_|FOLLOW_|SIGN_)", "Gota · resortes y tiempos"),
    (r"^(SAMPLE_WINDOW|SENSITIVITY|MAX_DEFORMATION|RESPONSE_TIME)$", "Gota · deformación elástica"),
    (r"^(BAR_|LENS_)", "Gota · vidrio interior y lente"),
    (r"^(PILL_|HELD_|TWO_PHASE)", "Gota · tamaño y agarre"),
]
FILE_GROUPS = {
    "GlassNavBar.kt": "Navbar · plegado y medidas",
    "FloatingBottomBar.kt": "Navbar · medidas generales",
    "LiquidGlass.kt": "Liquid glass · material global",
    "FloatingTabBar.kt": "Gota · tamaño y agarre",
    "GlassSelectionPill.kt": "Gota · otros",
}

def group_of(path: str, name: str) -> str:
    for pattern, label in GROUPS:
        if re.match(pattern, name) and (path.endswith("GlassSelectionPill.kt") or path.endswith("FloatingTabBar.kt")):
            return label
    return FILE_GROUPS.get(Path(path).name, Path(path).name)


def comment_above(lines, i):
    j = i - 1
    while j >= 0 and not lines[j].strip():
        j -= 1
    if j < 0:
        return ""
    text = lines[j].strip()
    m = re.match(r"^/\*\*\s*(.*?)\s*\*/$", text) or re.match(r"^//\s*(.*)$", text)
    if m:
        return m.group(1)
    if text.endswith("*/"):
        k = j
        parts = []
        while k >= 0 and not lines[k].strip().startswith("/**"):
            parts.append(lines[k].strip().lstrip("*/ ").strip())
            k -= 1
        parts.append(lines[k].strip().lstrip("/* ").strip()) if k >= 0 else None
        return " ".join(p for p in reversed(parts) if p)[:240]
    return ""


def parse(text: str, path: str):
    out = []
    lines = text.split("\n")
    for i, line in enumerate(lines):
        m = LINE.match(line)
        if not m:
            continue
        name = m.group("name")
        num = m.group("num")
        suf = m.group("suf") or ""
        kind = "int" if ("." not in num and suf in ("", "L")) else "float"
        out.append({
            "id": f"{Path(path).name}:{name}",
            "file": path,
            "name": name,
            "line": i + 1,
            "value": float(num),
            "text": num,
            "unit": {"f": "", "L": "", ".dp": "dp", ".sp": "sp"}.get(suf, ""),
            "kind": kind,
            "suffix": suf,
            "doc": comment_above(lines, i),
            "group": group_of(path, name),
        })
    return out


def humanize(name: str) -> str:
    return name.replace("_", " ").lower().capitalize()


def with_ranges(params):
    for p in params:
        v = p["value"]
        info = INFO.get(p["id"])
        if info:
            p["title"], p["note"], p["min"], p["max"], p["step"] = info
        else:
            p["title"] = humanize(p["name"])
            p["note"] = p["doc"]
            lo = 0.0 if v >= 0 else v * 3
            hi = max(1.0, abs(v) * 3) if v >= 0 else 0.0
            if p["kind"] == "int":
                step = 1 if hi <= 200 else 10
            else:
                step = 0.005 if hi <= 1 else 0.05 if hi <= 10 else 0.5 if hi <= 100 else 5
            p["min"], p["max"], p["step"] = lo, round(hi, 4), step
        # A value outside its range stretches the range, so it can always be shown.
        p["min"] = min(p["min"], v)
        p["max"] = max(p["max"], v)
    return params


def read_files(ref=None):
    params = []
    for f in FILES:
        if ref:
            r = subprocess.run(["git", "show", f"{ref}:{f}"], cwd=ROOT, capture_output=True, text=True)
            text = r.stdout if r.returncode == 0 else ""
        else:
            text = (ROOT / f).read_text()
        params += parse(text, f)
    return params


def fmt(p, value: float, like: str = "") -> str:
    """The number as source text. Written the way the line already was where it can be: `900f` stays `900f`."""
    if p["kind"] == "int":
        return str(int(round(value)))
    s = f"{value:.6f}".rstrip("0")
    if s.endswith("."):
        s = s[:-1]
        if p["suffix"] == "":   # a plain Double constant needs its point; `900f` and `7.dp` are fine without
            s += ".0"
    return s


def write_values(values: dict, texts: dict = None) -> int:
    """values: id -> number. Rewrites only those lines' numbers. Returns how many lines changed."""
    changed = 0
    current = {p["id"]: p for p in read_files()}
    by_file = {}
    for pid, val in values.items():
        p = current.get(pid)
        if p is not None:
            by_file.setdefault(p["file"], []).append((p, float(val)))
    for f, items in by_file.items():
        path = ROOT / f
        lines = path.read_text().split("\n")
        for p, val in items:
            i = p["line"] - 1
            m = LINE.match(lines[i])
            if not m or m.group("name") != p["name"]:
                continue
            new = (texts or {}).get(p["id"]) or fmt(p, val)
            if abs(float(m.group("num")) - float(new)) < 1e-9:
                continue
            lines[i] = f'{m.group("head")}{new}{m.group("suf") or ""}{m.group("tail")}'
            changed += 1
        path.write_text("\n".join(lines))
    return changed


class Job:
    def __init__(self):
        self.lock = threading.Lock()
        self.state = "idle"  # idle | running | ok | error
        self.log = []
        self.started = 0.0
        self.finished = 0.0
        self.note = ""

    def snapshot(self):
        with self.lock:
            return {
                "state": self.state,
                "log": self.log[-40:],
                "seconds": round((self.finished or time.time()) - self.started, 1) if self.started else 0,
                "note": self.note,
                "device": DEVICE,
            }

    def run_install(self):
        with self.lock:
            if self.state == "running":
                return False
            self.state = "running"
            self.log = ["Compilando e instalando…"]
            self.started = time.time()
            self.finished = 0.0
            self.note = ""
        threading.Thread(target=self._install, daemon=True).start()
        return True

    def _install(self):
        env = dict(os.environ, ANDROID_SERIAL=DEVICE)
        try:
            proc = subprocess.Popen(
                ["./gradlew", ":app:installDevDebug", "-q"], cwd=ROOT, env=env,
                stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True,
            )
            for line in proc.stdout:
                if line.startswith("w:"):
                    continue
                with self.lock:
                    self.log.append(line.rstrip())
            code = proc.wait()
            with self.lock:
                self.state = "ok" if code == 0 else "error"
                self.note = "Instalada en " + DEVICE if code == 0 else f"Falló (código {code})"
                self.finished = time.time()
        except Exception as e:  # noqa: BLE001
            with self.lock:
                self.state = "error"
                self.note = str(e)
                self.finished = time.time()


JOB = Job()


class Handler(BaseHTTPRequestHandler):
    def log_message(self, *args):  # quiet
        pass

    def send(self, code, body, ctype="application/json"):
        data = body if isinstance(body, bytes) else body.encode()
        self.send_response(code)
        self.send_header("Content-Type", ctype)
        self.send_header("Content-Length", str(len(data)))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(data)

    def body(self):
        n = int(self.headers.get("Content-Length") or 0)
        return json.loads(self.rfile.read(n) or b"{}")

    def do_GET(self):
        if self.path in ("/", "/index.html"):
            self.send(200, (HERE / "index.html").read_bytes(), "text/html; charset=utf-8")
        elif self.path == "/api/params":
            now = with_ranges(read_files())
            head = {p["id"]: p["value"] for p in read_files("HEAD")}
            for p in now:
                p["head"] = head.get(p["id"], p["value"])
            self.send(200, json.dumps({"params": now, "device": DEVICE}))
        elif self.path == "/api/job":
            self.send(200, json.dumps(JOB.snapshot()))
        else:
            self.send(404, "{}")

    def do_POST(self):
        if self.path == "/api/apply":
            values = self.body().get("values", {})
            changed = write_values(values)
            started = JOB.run_install()
            self.send(200, json.dumps({"changed": changed, "started": started}))
        elif self.path == "/api/write":
            changed = write_values(self.body().get("values", {}))
            self.send(200, json.dumps({"changed": changed}))
        elif self.path == "/api/reset":
            heads = read_files("HEAD")
            changed = write_values({p["id"]: p["value"] for p in heads}, {p["id"]: p["text"] for p in heads})
            self.send(200, json.dumps({"changed": changed}))
        else:
            self.send(404, "{}")


def main():
    server = ThreadingHTTPServer(("127.0.0.1", PORT), Handler)
    print(f"Glass tuner en http://127.0.0.1:{PORT}  (dispositivo {DEVICE}, repo {ROOT})", flush=True)
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        sys.exit(0)


if __name__ == "__main__":
    main()
