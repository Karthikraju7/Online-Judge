import json, os, statistics, sys, time, urllib.request
from concurrent.futures import ThreadPoolExecutor

BASE = "http://localhost:8080"
TOKEN = os.environ.get("TOKEN", "PASTE_JWT_HERE")
SLUG = "two-sum"
LANGUAGE = "cpp"
TOTAL = 20
LEVELS = [1, 5, 10, 10, 10]
POLL_SEC = 0.2
TIMEOUT_SEC = 180
LABEL = sys.argv[1] if len(sys.argv) > 1 else "run"

HEADERS = {"Content-Type": "application/json", "Authorization": "Bearer " + TOKEN}
code = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "solution.txt"), encoding="utf-8").read()

def call(method, path, body=None):
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(BASE + path, data=data, method=method, headers=HEADERS)
    with urllib.request.urlopen(req, timeout=60) as r:
        return json.loads(r.read())

def submit(_):
    t0 = time.perf_counter()
    try:
        data = call("POST", "/problems/submit", {"code": code, "language": LANGUAGE, "slug": SLUG})
        submit_ms = (time.perf_counter() - t0) * 1000
        sid = data["submissionId"]
        while time.perf_counter() - t0 < TIMEOUT_SEC:
            time.sleep(POLL_SEC)
            s = call("GET", f"/problems/submissions/{sid}")
            if s["status"] in ("COMPLETED", "FAILED"):
                return submit_ms, (time.perf_counter() - t0) * 1000, s.get("verdict") or "?"
        return submit_ms, TIMEOUT_SEC * 1000, "ERROR timeout"
    except Exception as e:
        return 0, (time.perf_counter() - t0) * 1000, "ERROR " + str(e)

def p95(xs):
    return xs[max(0, int(len(xs) * 0.95) - 1)]

print("warm-up:", submit(0))

lines = []
for level in LEVELS:
    start = time.perf_counter()
    with ThreadPoolExecutor(max_workers=level) as pool:
        results = list(pool.map(submit, range(TOTAL)))
    wall = time.perf_counter() - start

    good = [r for r in results if not r[2].startswith("ERROR")]
    sub = sorted(r[0] for r in good) or [0]
    e2e = sorted(r[1] for r in good) or [0]
    accepted = sum(1 for r in results if "Accepted" in r[2])
    others = {r[2] for r in results if "Accepted" not in r[2]}

    line = (f"[{LABEL}] concurrency {level:>2}: accepted {accepted}/{TOTAL} | "
            f"submit API median {statistics.median(sub):.0f} ms p95 {p95(sub):.0f} ms | "
            f"end-to-end median {statistics.median(e2e):.0f} ms p95 {p95(e2e):.0f} ms | "
            f"throughput {TOTAL / wall:.2f} submissions/s")
    print(line)
    lines.append(line)
    if others:
        print("   other verdicts:", others)

with open(os.path.join(os.path.dirname(os.path.abspath(__file__)), "results.txt"), "a", encoding="utf-8") as f:
    f.write("\n".join(lines) + "\n\n")