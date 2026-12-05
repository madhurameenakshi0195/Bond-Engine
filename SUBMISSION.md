# Problem 1 – High-Precision Bond Pricing Engine
**Candidate Name:** Madhura Meenakshi C
**Institution & Roll Identifier:** VIT Bhopal | [23BEY10070]
**GitHub Repository Link:** https://github.com/madhurameenakshi0195/Bond-Engine
**Target Commit Hash:** 

## 1. Problem Definition
Price bonds deterministically and at high throughput from term-sheet conventions (day count, business-day rule, frequency, face, coupon), and expose price, accrued interest, yield, risk and demand sensitivity. The same input must always give the same output, and bad input must be rejected precisely instead of crashing.

## 2. Solution Approach with Use Case
1. A trader submits terms plus a settlement date and either a yield or a clean price (exactly one).
2. The engine returns clean, dirty, accrued, YTM, Macaulay/modified duration and convexity.
3. `/risk` returns DV01 and a ladder of full reprices at yield shifts (default -100/-50/+50/+100 bp), next to duration and duration+convexity estimates.
4. `/elasticity` simulates demand response to a yield shock.
5. `/price/batch` prices up to 100,000 bonds; failures are reported per item.
6. `/market/price` prices from the latest CSV observation.

Trade-offs: `double` arithmetic inside the solver for speed, `BigDecimal` (scale 8, HALF_EVEN) at the output boundary for money values. Java parallel streams for batches (simple, order-preserving) instead of a custom executor.

## 3. User Interface
Single-page UI served at `/` for pricing, schedules, risk and elasticity; invalid requests show an error box naming the failing field.

## 4. System Architecture & Technical Approach
**Formulation.** Dirty = sum of CF_j · v^(w+j), with v = 1/(1+y/f), w = fraction of the current period remaining, accrued = coupon · elapsed fraction, clean = dirty - accrued. Duration and convexity are analytic sums over the same terms.
**Yield solve.** Newton-Raphson safeguarded by a bisection bracket on [-50%, +500%]: fast convergence, and it cannot diverge because a step outside the bracket falls back to bisection (tolerance 1e-12).
**Structures.** Schedules are immutable and cached in a `ConcurrentHashMap` keyed by the term sheet, so repeated pricing skips schedule generation. Coupon flows are held in primitive `double[]` for tight loops. `StrictMath.pow` is used for cross-platform reproducibility.

## 5. Invariants, Concurrency & Edge Conditions
Invariants (all tested): dirty = clean + accrued exactly; price strictly decreases as yield rises; yield -> price -> yield round-trips; coupon = yield prices at par on a coupon date; zero-coupon matches the closed form; analytic duration/convexity match numerical derivatives; identical inputs give identical outputs across threads; batch output order equals input order.
Edge cases: settlement on issue date and one day before maturity, negative and near-zero yields, 1-month to 30-year bonds, illegal inputs, unknown JSON fields, malformed CSV rows (rejected with line number and reason).
54 tests across 8 classes.

## 6. Empirical Benchmarks & Performance Metrics
Environment: Docker on MacBook Air (Linux aarch64 container), Java 21.0.5, 8 cores, seed 42, 2,000 random bonds (1-30y, frequency 1/2/4/12, 5 day counts). Latency is per bond, single thread; the first run of each bond includes JIT warm-up, which is done before timing.

| Workload | p50 | p95 | p99 |
|---|---|---|---|
| Price from yield, cold cache (schedule built) | 59.0 µs | 248.6 µs | 304.7 µs |
| Price from yield, warm cache | 1.7 µs | 3.4 µs | 4.6 µs |
| YTM solve from clean price, warm cache | 3.8 µs | 10.3 µs | 23.3 µs |

Schedule caching cuts latency about 35× at p50. Parallel batch of 200,000 requests: 0.13 s, about 1.49M bonds/sec, no errors.

Sequential vs parallel (warm cache, median of 7 runs): at 10,000 bonds, 678K vs 3.52M bonds/sec (5.2× on 8 cores). At 1 bond, parallel is slower (4.96 µs vs 1.08 µs) because of fork-join overhead, so small requests should not use the parallel path.
 