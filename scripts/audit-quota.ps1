param(
    [int]$Days = 7,
    [int]$Top = 10,
    [int]$CacheMissThreshold = 35000,
    [string]$BrainDir = ""
)

$ErrorActionPreference = "Stop"

if (-not $BrainDir) {
    $BrainDir = Join-Path $env:USERPROFILE ".gemini\antigravity-cli\brain"
}

if (-not (Test-Path $BrainDir)) {
    Write-Error "Diretorio de transcripts nao encontrado: $BrainDir"
    exit 1
}

$pyCode = @'
import json
import os
import sys
from datetime import datetime, timedelta, timezone
from pathlib import Path

brain_dir = Path(sys.argv[1])
days = int(sys.argv[2])
top_n = int(sys.argv[3])
miss_threshold = int(sys.argv[4])

now_local = datetime.now().astimezone()
cutoff = now_local - timedelta(days=days)

by_model = {}
convs = []
alerts = []

for entry in brain_dir.iterdir():
    if not entry.is_dir():
        continue
    t_path = entry / ".system_generated" / "logs" / "transcript.jsonl"
    if not t_path.exists():
        continue
    mtime = datetime.fromtimestamp(t_path.stat().st_mtime).astimezone()
    if mtime < cutoff:
        continue

    turns = 0
    fresh_in = 0
    cache_in = 0
    out_tok = 0
    max_ctx = 0
    big_misses = 0
    big_miss_tokens = 0
    long_ctx_turns = 0
    models = {}
    first_ts = None
    last_ts = None
    first_prompt = ""

    with t_path.open("r", encoding="utf-8", errors="replace") as f:
        for line in f:
            line = line.strip()
            if not line:
                continue
            try:
                ev = json.loads(line)
            except json.JSONDecodeError:
                continue

            ts = ev.get("created_at")
            if ts:
                if not first_ts:
                    first_ts = ts
                last_ts = ts

            if ev.get("type") == "USER_INPUT" and not first_prompt:
                raw = (ev.get("content") or "").replace("\r", " ").replace("\n", " ")
                raw = raw.replace("<USER_REQUEST>", "").replace("</USER_REQUEST>", "").strip()
                first_prompt = " ".join(raw.split())[:72]

            if ev.get("type") != "PLANNER_RESPONSE":
                continue

            turns += 1
            m = ev.get("model", "unknown")
            models[m] = models.get(m, 0) + 1

            it = ev.get("input_tokens") or 0
            ct = ev.get("cache_read_tokens") or 0
            ot = ev.get("output_tokens") or 0
            ctx = it + ct

            fresh_in += it
            cache_in += ct
            out_tok += ot
            if ctx > max_ctx:
                max_ctx = ctx
            if ctx > 200000:
                long_ctx_turns += 1
            if ct == 0 and it >= miss_threshold:
                big_misses += 1
                big_miss_tokens += it

            md = by_model.setdefault(
                m, {"turns": 0, "fresh_in": 0, "cache_in": 0, "out": 0, "misses": 0, "miss_tok": 0}
            )
            md["turns"] += 1
            md["fresh_in"] += it
            md["cache_in"] += ct
            md["out"] += ot
            if ct == 0 and it >= miss_threshold:
                md["misses"] += 1
                md["miss_tok"] += it

    if turns == 0:
        continue

    def fmt_local(iso_str):
        if not iso_str:
            return "?"
        try:
            return datetime.fromisoformat(iso_str.replace("Z", "+00:00")).astimezone().strftime("%d/%m %H:%M")
        except Exception:
            return iso_str[:16]

    primary_model = max(models.items(), key=lambda kv: kv[1])[0]
    weight = fresh_in + (out_tok * 5) + (cache_in // 10)
    convs.append(
        {
            "id": entry.name[:8],
            "window": f"{fmt_local(first_ts)}->{fmt_local(last_ts)}",
            "model": primary_model,
            "turns": turns,
            "fresh_in": fresh_in,
            "cache_in": cache_in,
            "out": out_tok,
            "max_ctx": max_ctx,
            "long_ctx_turns": long_ctx_turns,
            "big_misses": big_misses,
            "big_miss_tokens": big_miss_tokens,
            "prompt": first_prompt or "(subagent / sem prompt direto)",
            "weight": weight,
        }
    )

    if max_ctx > 200000 or big_miss_tokens >= 100000:
        alerts.append(
            f"  - {entry.name[:8]} ({primary_model}): max_ctx={max_ctx:,} ({long_ctx_turns} turnos >200k), "
            f"cache_misses={big_misses} ({big_miss_tokens:,} fresh tokens)"
        )

print(f"=== AUDITORIA DE COTA (ultimos {days} dias) ===")
print(f"{'Modelo':32s} | {'Turnos':>6s} | {'Fresh In':>11s} | {'Cache Read':>12s} | {'Output':>9s} | {'Misses>=' + str(miss_threshold//1000) + 'k':>12s}")
print("-" * 97)
for m, d in sorted(by_model.items(), key=lambda kv: -(kv[1]["fresh_in"] + kv[1]["out"] * 5)):
    miss_col = f"{d['misses']} ({d['miss_tok']//1000}k)" if d["misses"] else "0"
    print(
        f"{m:32s} | {d['turns']:6d} | {d['fresh_in']:11,d} | {d['cache_in']:12,d} | {d['out']:9,d} | {miss_col:>12s}"
    )

print(f"\n=== TOP {min(top_n, len(convs))} CONVERSAS MAIS PESADAS ===")
for c in sorted(convs, key=lambda x: -x["weight"])[:top_n]:
    print(
        f"{c['id']} | {c['window']} | {c['model']:26s} | turns={c['turns']:3d} | "
        f"fresh={c['fresh_in']:9,d} | out={c['out']:7,d} | max_ctx={c['max_ctx']:7,d} | misses={c['big_misses']}"
    )
    print(f"   {c['prompt']}")

if alerts:
    print("\n=== ALERTAS (Long Context >200k ou Cache Miss >=100k) ===")
    for a in alerts[:10]:
        print(a)
else:
    print("\nNenhum alerta de long context (>200k) ou cache miss grave (>=100k) no periodo.")
'@

$pyCode | python - $BrainDir $Days $Top $CacheMissThreshold
exit $LASTEXITCODE
