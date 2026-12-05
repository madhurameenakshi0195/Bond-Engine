# Yubi Challenge – Problem 1: High-Precision Bond Pricing Engine

Deterministic, high-throughput bond pricing in Java 21 + Spring Boot 3.3.5.
Handles term-sheet conventions (day counts, business-day rules, coupon frequency),
cash-flow schedules, clean/dirty/accrued, yield <-> price solving, duration/convexity,
DV01 + yield-shift ladder, price elasticity of demand, batch pricing and CSV market data.

## Run (one command, needs only Docker)
The first run downloads the base Java image (about 200 MB, time depends on your network). Once cached, make run builds and runs end to end in about 4 seconds.

```bash
make run
```

Builds the container and runs the end-to-end demo on `data/sample_bonds.csv` and
`data/market_data.csv`: prices every bond, prints DV01, prints one cash-flow schedule,
prices from market data, then runs the benchmark. Target: under 3 minutes.

Other commands:

| Command | What it does |
|---|---|
| `make test` | Full automated suite (unit, edge-case, invariant, API tests) in a pinned Maven container |
| `make serve` | REST API + UI at http://localhost:8080 |

## Layout

```
README.md  SUBMISSION.md  Dockerfile  Makefile  pom.xml
src/main/java/com/yubi/bond/
    core/   pricing engine, schedules, day counts, risk, elasticity, batch, market data
    api/    REST controller + field-level error mapping
tests/java/com/yubi/bond/    <- the test suite ("tests/" equivalent; Maven standard layout)
data/       sample_bonds.csv, market_data.csv
```

## Architecture flow

```
term sheet (BondTerms) --> ScheduleGenerator --> ScheduleCache (immutable, shared across threads)
                                                      |
settlement date --> locate current period --> accrued + remaining cash flows
                                                      |
        yield --> PV of flows ----------------------> dirty -> clean = dirty - accrued
        clean price --> Newton-Raphson bracketed by bisection --> yield
                                                      |
                     duration / convexity / DV01 / scenario ladder / elasticity
BatchPricer: parallel over items, output order = input order, one bad item never fails the batch
```

## REST API (`/api/v1`)

`POST /price`, `POST /price/batch`, `POST /schedule`, `POST /risk`, `POST /elasticity`,
`POST /market/price`, `GET /market/quotes`. Invalid input returns a field-level error
(e.g. `{"field": "settlement", ...}`).

## Price your own bonds

**1. CSV file** (same columns as `data/sample_bonds.csv`):

```bash
make price FILE=path/to/my_bonds.csv
```

Columns: `id,face,coupon,frequency,issue,maturity,daycount,bdc,settle,mode,value`
- `coupon` is a fraction (0.0725 = 7.25%); `frequency` must divide 12 (1,2,3,4,6,12)
- `daycount`: `THIRTY_360`, `THIRTY_E_360`, `ACT_360`, `ACT_365F`, `ACT_ACT_ICMA`
- `bdc`: `NONE`, `FOLLOWING`, `MODIFIED_FOLLOWING`; dates are `YYYY-MM-DD`
- `mode` is `YIELD` (value = yield, e.g. 0.0712) or `PRICE` (value = clean price per 100)

Malformed rows are reported with their line number and skipped; invalid bonds are shown as `REJECTED [field: ...]`.

**2. REST API / UI** (`make serve`, then open http://localhost:8080):

```bash
curl -X POST localhost:8080/api/v1/price -H 'Content-Type: application/json' -d '{
  "terms": {"faceValue":100,"couponRate":0.0726,"frequency":2,
            "issueDate":"2023-02-06","maturityDate":"2033-02-06",
            "dayCount":"THIRTY_360","businessDayConvention":"MODIFIED_FOLLOWING"},
  "settlement":"2024-03-12", "yield":0.0712 }'
```

Give exactly one of `yield` or `cleanPrice`. Use `/price/batch` with a JSON array for many bonds, `/risk` for DV01 and yield shifts, `/schedule` for cash flows.

## Reproducibility

Java 21 (Temurin JDK/JRE) and Maven 3.9.9 images are pinned in the Dockerfile. `make run` compiles the dependency-free core with javac (no downloads); every library
version is pinned by the Spring Boot 3.3.5 parent POM.