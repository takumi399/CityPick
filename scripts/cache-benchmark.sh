#!/usr/bin/env bash
# CityPick-城觅 笔记详情接口缓存对比压测脚本
# 对比：命中 Redis 详情缓存 vs 携带 X-Benchmark-Bypass-Cache: true 绕过缓存直查 MySQL
# 注意：后端默认关闭缓存旁路（ALLOW_CACHE_BYPASS=false），压测前请以 ALLOW_CACHE_BYPASS=true 启动后端：
#   cd backend && ALLOW_CACHE_BYPASS=true ./mvnw spring-boot:run
# 用法：./scripts/cache-benchmark.sh [BASE_URL] [CONCURRENCY] [TOTAL_REQUESTS]
set -euo pipefail

BASE_URL="${1:-${BASE_URL:-http://127.0.0.1:8081}}"
CONCURRENCY="${2:-20}"
TOTAL_REQUESTS="${3:-1000}"
NOTE_ID="${NOTE_ID:-1}"
WARMUP_REQUESTS="${WARMUP_REQUESTS:-100}"

command -v python3 >/dev/null 2>&1 || {
  echo "缺少 python3，无法执行并发压测" >&2
  exit 1
}

python3 - "$BASE_URL" "$NOTE_ID" "$CONCURRENCY" "$TOTAL_REQUESTS" "$WARMUP_REQUESTS" <<'PY'
import concurrent.futures
import http.client
import json
import math
import statistics
import sys
import threading
import time
import urllib.parse

base_url = sys.argv[1].rstrip("/")
note_id = int(sys.argv[2])
concurrency = int(sys.argv[3])
total_requests = int(sys.argv[4])
warmup_requests = int(sys.argv[5])

parsed = urllib.parse.urlparse(base_url)
host = parsed.hostname or "127.0.0.1"
port = parsed.port or (443 if parsed.scheme == "https" else 80)
path = f"{parsed.path}/api/notes/{note_id}"

thread_local = threading.local()


def get_conn():
    conn = getattr(thread_local, "conn", None)
    if conn is None:
        conn = http.client.HTTPConnection(host, port, timeout=10)
        thread_local.conn = conn
    return conn


def one_request(headers):
    t0 = time.perf_counter()
    try:
        conn = get_conn()
        conn.request("GET", path, headers=headers)
        resp = conn.getresponse()
        body = resp.read()
        dt_ms = (time.perf_counter() - t0) * 1000.0
        if resp.status != 200:
            return False, dt_ms, f"HTTP {resp.status}"
        data = json.loads(body)
        if data.get("code") != 0:
            return False, dt_ms, f"code={data.get('code')}"
        return True, dt_ms, None
    except Exception as exc:
        thread_local.conn = None
        dt_ms = (time.perf_counter() - t0) * 1000.0
        return False, dt_ms, str(exc)


def percentile(sorted_vals, pct):
    if not sorted_vals:
        return 0.0
    idx = math.ceil(pct / 100.0 * len(sorted_vals)) - 1
    idx = max(0, min(idx, len(sorted_vals) - 1))
    return sorted_vals[idx]


def warmup():
    for hdrs in ({}, {"X-Benchmark-Bypass-Cache": "true"}):
        for _ in range(warmup_requests):
            ok, _, err = one_request(hdrs)
            if not ok:
                raise RuntimeError(f"warmup failed: {err}")


def run_benchmark(label, headers):
    latencies = []
    errors = []
    wall_start = time.perf_counter()
    with concurrent.futures.ThreadPoolExecutor(max_workers=concurrency) as pool:
        futures = [pool.submit(one_request, headers) for _ in range(total_requests)]
        for fut in concurrent.futures.as_completed(futures):
            ok, dt_ms, err = fut.result()
            if ok:
                latencies.append(dt_ms)
            else:
                errors.append(err)
    wall_elapsed = time.perf_counter() - wall_start

    latencies.sort()
    ok_count = len(latencies)
    qps = ok_count / wall_elapsed if wall_elapsed > 0 else 0.0
    avg_ms = statistics.mean(latencies) if latencies else 0.0
    p50_ms = percentile(latencies, 50)
    p95_ms = percentile(latencies, 95)
    p99_ms = percentile(latencies, 99)

    print(f"[{label}]")
    print(f"  目标接口:        GET {base_url}/api/notes/{note_id}")
    print(f"  并发 / 总量:     {concurrency} / {total_requests} (预热每路 {warmup_requests} 次)")
    print(f"  成功 / 失败:     {ok_count} / {len(errors)}")
    print(f"  总耗时:          {wall_elapsed:.3f} s")
    print(f"  吞吐 QPS:        {qps:.2f} req/s")
    print(f"  平均耗时:        {avg_ms:.2f} ms")
    print(f"  P50 / P95 / P99: {p50_ms:.2f} ms / {p95_ms:.2f} ms / {p99_ms:.2f} ms")
    if errors:
        print(f"  错误示例:        {errors[0]}")
    return {
        "qps": qps,
        "avg_ms": avg_ms,
        "p95_ms": p95_ms,
        "errors": len(errors),
    }


print("=== CityPick-城觅 笔记详情缓存对比压测 ===")
warmup()
bypass = run_benchmark("场景 B：绕过缓存直查 MySQL (X-Benchmark-Bypass-Cache: true)", {"X-Benchmark-Bypass-Cache": "true"})
hit = run_benchmark("场景 A：命中 Redis 详情缓存", {})

print("\n[对比汇总]")
if bypass["qps"] > 0:
    print(f"  QPS 提升倍数:    {hit['qps'] / bypass['qps']:.2f}x ({hit['qps']:.2f} vs {bypass['qps']:.2f} req/s)")
if bypass["avg_ms"] > 0:
    avg_drop = (1.0 - hit["avg_ms"] / bypass["avg_ms"]) * 100.0
    print(f"  平均耗时下降:    {avg_drop:.1f}% ({hit['avg_ms']:.2f} ms vs {bypass['avg_ms']:.2f} ms)")
if bypass["p95_ms"] > 0:
    p95_drop = (1.0 - hit["p95_ms"] / bypass["p95_ms"]) * 100.0
    print(f"  P95 耗时下降:    {p95_drop:.1f}% ({hit['p95_ms']:.2f} ms vs {bypass['p95_ms']:.2f} ms)")

if hit["errors"] > 0 or bypass["errors"] > 0:
    sys.exit(1)
PY
