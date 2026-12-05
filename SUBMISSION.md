# Problem 1 – High-Precision Bond Pricing Engine
**Candidate Name:** Madhura Meenakshi C
**Institution & Roll Identifier:** VIT Bhopal University| 23BEY10070
**GitHub Repository Link:** https://github.com/madhurameenakshi0195/Bond-Engine
**Target Commit Hash:** 795af5946a37d8afb9d2dedcda521696ca9f1f1a

## 1. Problem Definition
Given a bond's term sheet (face value, coupon, frequency, day count, business-day rule, dates), the engine should produce a price, accrued interest, yield and risk numbers. Two things mattered most: the same input must always give the same output, and bad input must be rejected with a clear reason, never a crash.

## 2. Solution Approach with Use Case
Here is how a trader would use it:
1. Send the term sheet, a settlement date, and either a yield or a clean price (exactly one).
2. Get back clean, dirty and accrued price, YTM, duration and convexity.
3. Call `/risk` for DV01 and a ladder of full reprices at yield shifts (default ±50/±100 bp) beside duration and convexity estimates.
4. Call `/elasticity` to simulate demand response to a yield shock.
5. Send up to 100,000 bonds to `/price/batch`; a bad bond is reported on its own row.
6. Call `/market/price` to price from the latest CSV quote.

Main trade-off: the solver uses `double` for speed, and `BigDecimal` (scale 8, HALF_EVEN) only at the output boundary. Batches use Java parallel streams (simple, order-preserving) rather than a custom executor.

## 3. User Interface
A single-page UI at `/` for pricing, schedules, risk and elasticity. Errors name the failing field.

## 4. System Architecture & Technical Approach
**Formulation.** Dirty price is the sum of CF_j · v^(w+j), where v = 1/(1+y/f) and w is the fraction of the current period still to run. Accrued is the coupon times the elapsed fraction, and clean = dirty − accrued. Duration and convexity come from the same terms analytically.
**Yield solve.** Newton-Raphson inside a bisection bracket on [-50%, +500%]. A step that leaves the bracket falls back to bisection, so it can't diverge (tolerance 1e-12).
**Data structures.** Immutable schedules are cached in a `ConcurrentHashMap` keyed by term sheet, so repeat pricing skips generation. Coupons sit in a primitive `double[]` for tight loops, and `StrictMath.pow` keeps results reproducible across platforms.

## 5. Invariants, Concurrency & Edge Conditions
Tested invariants: dirty = clean + accrued exactly; price strictly falls as yield rises; yield → price → yield round-trips; coupon = yield gives par on a coupon date; zero-coupon matches the closed form; analytic duration/convexity match numerical derivatives; identical inputs give identical outputs across threads; batch output order equals input order.
Edge cases: settlement on the issue date and one day before maturity, negative and near-zero yields, 1-month to 50-year bonds, illegal inputs, unknown JSON fields, malformed CSV rows (line number and reason). 54 tests in 8 classes.

## 6. Empirical Benchmarks & Performance Metrics
Environment: Docker on a MacBook Air (Linux aarch64), Java 21.0.5, 8 cores, seed 42, 2,000 random bonds (1-30y, frequency 1/2/4/12, 5 day counts). Latency is per bond, single thread, after JIT warm-up.

| Workload | p50 | p95 | p99 |
|---|---|---|---|
| Price from yield, cold cache | 59.0 µs | 248.6 µs | 304.7 µs |
| Price from yield, warm cache | 1.7 µs | 3.4 µs | 4.6 µs |
| YTM solve from clean price, warm cache | 3.8 µs | 10.3 µs | 23.3 µs |

The schedule cache makes pricing about 35× faster at p50. A parallel batch of 200,000 requests took 0.13 s (~1.49M bonds/sec), no errors. At 10,000 bonds, parallel hit 3.52M bonds/sec vs 678K sequential (5.2× on 8 cores). For a single bond parallel is slower (4.96 µs vs 1.08 µs) from fork-join overhead, so small requests should stay sequential.

## 7. Trade-Off Analysis & Scalability Limits
- Speed vs exactness: `double` inside the solver, rounding once at the boundary.
- Memory vs speed: the schedule cache is capped at 400,000 periods and is cleared entirely on overflow.

What I expect to break at 10× load:
1. **Clear-on-overflow cache** thrashes with many distinct term sheets -> bounded LRU (e.g. Caffeine).
2. **Shared ForkJoin pool** -> dedicated executor for batches.
3. **Large JSON batches** -> stream or chunk them.
4. **Single node** -> stateless replicas sharded by bond id.

## 8. AI Assistance Audit Log
Tools used: [Claude, ChatGPT].
Flaw 1: the Dockerfile ran a full Maven download on every build, claiming "well under 3 minutes". Cold runs measured 4:00-8:04 with ~2 s CPU, pointing to network waiting. The core has no dependencies, so `make run` now compiles with javac only; Maven is used for `serve`/`test`.
Flaw 2: after I moved tests to a top-level `tests/` folder, Maven printed BUILD SUCCESS with "No tests to run". The AI's first fix assumed the wrong folder layout; checking the real tree showed `src/tests`. I moved it, set `testSourceDirectory` in the pom, and verified all 54 tests from a fresh clone.