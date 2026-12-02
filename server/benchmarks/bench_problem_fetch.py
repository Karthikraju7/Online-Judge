import os, statistics, sys, time, urllib.request

BASE = "http://localhost:8080"
TOKEN = os.environ.get("TOKEN", "PASTE_JWT_HERE")
SLUG = "two-sum"
N = 300
LABEL = sys.argv[1] if len(sys.argv) > 1 else "run"

def get():
    req = urllib.request.Request(f"{BASE}/problems/{SLUG}", headers={"Authorization": "Bearer " + TOKEN})
    t = time.perf_counter()
    with urllib.request.urlopen(req, timeout=30) as r:
        r.read()
    return (time.perf_counter() - t) * 1000

for _ in range(20):
    get()

xs = sorted(get() for _ in range(N))
line = (f"[{LABEL}] GET /problems/{SLUG} x{N}: median {statistics.median(xs):.1f} ms | "
        f"mean {statistics.mean(xs):.1f} ms | p95 {xs[int(N * 0.95) - 1]:.1f} ms")
print(line)
with open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "results.txt"), "a", encoding="utf-8") as f:
    f.write(line + "\n\n")