"""Benchmark các model Ollama (Base vs Distilled) trên tập eval.jsonl cho báo cáo đồ án."""

import argparse
import json
import time
import urllib.request
from pathlib import Path


def strip_fences(raw: str) -> str:
    s = raw.strip()
    if s.startswith("```"):
        nl = s.find("\n")
        end = s.rfind("```")
        if nl > 0 and end > nl:
            return s[nl + 1 : end].strip()
    return s


def call_ollama(base_url: str, model: str, messages: list[dict], json_mode: bool) -> tuple[str, float]:
    payload = {
        "model": model,
        "stream": False,
        "options": {"temperature": 0.2, "num_ctx": 2048},
        "messages": [m for m in messages if m["role"] != "assistant"],
    }
    if json_mode:
        payload["format"] = "json"
    req = urllib.request.Request(
        f"{base_url.rstrip('/')}/api/chat",
        data=json.dumps(payload).encode("utf-8"),
        headers={"Content-Type": "application/json"},
        method="POST",
    )
    t0 = time.perf_counter()
    with urllib.request.urlopen(req, timeout=120) as resp:
        data = json.loads(resp.read().decode("utf-8"))
    dt = time.perf_counter() - t0
    return data.get("message", {}).get("content", ""), dt


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--base-url", default="http://localhost:11434")
    parser.add_argument("--models", nargs="+", required=True, help="Ví dụ: qwen2.5:1.5b english-tutor")
    parser.add_argument("--eval", default="ai-distillation/data/eval.jsonl")
    args = parser.parse_args()

    samples = [
        json.loads(line)
        for line in Path(args.eval).read_text(encoding="utf-8").splitlines()
        if line.strip()
    ]

    for model in args.models:
        json_total = 0
        json_valid = 0
        latencies = []
        for s in samples:
            is_json = s.get("task") in ("plan", "vocab")
            out, dt = call_ollama(args.base_url, model, s["messages"], is_json)
            latencies.append(dt)
            if is_json:
                json_total += 1
                try:
                    json.loads(strip_fences(out))
                    json_valid += 1
                except Exception:
                    pass
        avg_lat = sum(latencies) / max(1, len(latencies))
        pct = (100.0 * json_valid / json_total) if json_total else 100.0
        print(
            f"Model={model} | Samples={len(samples)} | "
            f"JSON_Valid={json_valid}/{json_total} ({pct:.1f}%) | Avg_Latency={avg_lat:.2f}s"
        )


if __name__ == "__main__":
    main()
