package com.yubi.bond;

import com.yubi.bond.core.*;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.*;

/** One-command end-to-end run: prices the sample file, prints schedules for one bond, then benchmarks. */
public final class Demo {
    public static void main(String[] args) throws Exception {
        Path csv = Path.of(args.length > 0 ? args[0] : "data/sample_bonds.csv");
        List<BatchPricer.Item> items = readCsv(csv);
        if (items.isEmpty()) {
            System.out.println("No valid bonds found in " + csv + " (see skipped lines above).");
            return;
        }
        PricingEngine engine = new PricingEngine();
        BatchPricer batch = new BatchPricer(engine);

        System.out.println("=== Sample evaluation: " + items.size() + " bonds from " + csv + " ===");
        RiskAnalyzer riskAnalyzer = new RiskAnalyzer(engine);
        System.out.printf("%-36s %12s %12s %10s %9s %8s %9s %10s%n",
                "id", "clean/100", "dirty/100", "accrued", "YTM %", "ModDur", "Convex", "DV01/100");
        List<BatchPricer.Outcome> outcomes = batch.priceAll(items);
        for (int i = 0; i < outcomes.size(); i++) {
            BatchPricer.Outcome o = outcomes.get(i);
            if (o.error() != null) {
                System.out.printf("%-36s  REJECTED%s: %s%n", o.id(), o.errorField() == null ? "" : " [field: " + o.errorField() + "]", o.error());
            } else {
                PricingResult r = o.result();
                double dv01 = riskAnalyzer.analyze(items.get(i).terms(), items.get(i).settlement(), r, List.of()).dv01Per100();
                System.out.printf("%-36s %12s %12s %10s %9.4f %8.4f %9.3f %10.6f%n", o.id(),
                        r.cleanPrice().setScale(4, java.math.RoundingMode.HALF_EVEN),
                        r.dirtyPrice().setScale(4, java.math.RoundingMode.HALF_EVEN),
                        r.accruedInterest().setScale(4, java.math.RoundingMode.HALF_EVEN),
                        r.yieldToMaturity() * 100, r.modifiedDuration(), r.convexity(), dv01);
            }
        }

        BatchPricer.Item first = items.get(0);
        System.out.println("\n=== Cash-flow schedule for " + first.id() + " ===");
        for (Period p : engine.schedule(first.terms())) {
            System.out.printf("%s -> %s  pay %s  coupon %s  principal %s%n", p.accrualStart(), p.accrualEnd(),
                    p.paymentDate(), p.couponAmount().setScale(4, java.math.RoundingMode.HALF_EVEN),
                    p.principal().setScale(2, java.math.RoundingMode.HALF_EVEN));
        }
        marketData(engine, items);
        if (!(args.length > 1 && args[1].equals("--no-bench"))) benchmark();
    }

    // ------------------------------------------------------------------ market data

    private static void marketData(PricingEngine engine, List<BatchPricer.Item> items) {
        Path path = Path.of("data/market_data.csv");
        if (!Files.exists(path)) return;
        CsvMarketDataProvider provider = CsvMarketDataProvider.fromFile(path);
        System.out.println("\n=== Market data (" + path + ": " + provider.rowsRead() + " rows, "
                + provider.latestAll().size() + " bonds, " + provider.rejected().size() + " rejected) ===");
        for (CsvMarketDataProvider.Rejected r : provider.rejected())
            System.out.printf("rejected line %d: %s%n", r.line(), r.reason());
        MarketDataPricer pricer = new MarketDataPricer(provider, engine);
        for (BatchPricer.Item it : items) {
            if (provider.latest(it.id()).isEmpty()) continue;
            try {
                MarketDataPricer.Priced p = pricer.price(it.id(), it.terms(), it.settlement());
                System.out.printf("%-24s basis=%-10s clean=%s YTM=%.4f%% observed=%s source=%s%n", it.id(), p.basis(),
                        p.result().cleanPrice().setScale(4, java.math.RoundingMode.HALF_EVEN),
                        p.result().yieldToMaturity() * 100, p.quote().observedAt(), p.quote().source());
            } catch (PricingException e) {
                System.out.printf("%-24s REJECTED [field: %s]: %s%n", it.id(), e.field(), e.getMessage());
            }
        }
    }

    // ------------------------------------------------------------------ benchmark

    private static final int BOOK = 2_000;       // distinct bonds in the simulated book
    private static final int REPRICINGS = 100;   // how many times the book is repriced in the batch run

    private static void benchmark() {
        System.out.println("\n=== Benchmark ===");
        System.out.printf("env: Java %s | %s %s | cores=%d | seed=42 | book of %,d random bonds (1-30y, freq 1/2/4/12, 5 day-counts)%n",
                System.getProperty("java.version"), System.getProperty("os.name"),
                System.getProperty("os.arch"), Runtime.getRuntime().availableProcessors(), BOOK);

        BatchPricer wb = new BatchPricer(new PricingEngine());            // JIT warm-up on a different seed
        List<BatchPricer.Item> warm = randomItems(BOOK, 1);
        for (int i = 0; i < 20; i++) for (var it : warm) wb.priceOrThrow(it);

        List<BatchPricer.Item> book = randomItems(BOOK, 42);
        PricingEngine engine = new PricingEngine();
        BatchPricer bp = new BatchPricer(engine);

        report("price-from-yield, COLD cache (schedule built per bond)", timeEach(book, bp));
        report("price-from-yield, WARM cache (schedule reused)", timeEach(book, bp));

        List<BatchPricer.Item> asPrice = new ArrayList<>();
        for (var it : book) {
            double clean = engine.priceFromYield(it.terms(), it.settlement(), it.yield()).cleanPrice().doubleValue();
            asPrice.add(new BatchPricer.Item(it.id(), it.terms(), it.settlement(), null, clean));
        }
        report("YTM solve from clean price, WARM cache", timeEach(asPrice, bp));

        List<BatchPricer.Item> big = new ArrayList<>(BOOK * REPRICINGS);
        for (int i = 0; i < REPRICINGS; i++) big.addAll(book);
        long t0 = System.nanoTime();
        List<BatchPricer.Outcome> out = bp.priceAll(big);
        double sec = (System.nanoTime() - t0) / 1e9;
        long ok = out.stream().filter(o -> o.error() == null).count();
        System.out.printf("parallel batch (%d worker threads): %,d requests (%,d ok) in %.2fs -> %,.0f bonds/sec%n",
                Runtime.getRuntime().availableProcessors(), big.size(), ok, sec, big.size() / sec);

        scaling(book, bp);
    }

    /**
     * Same workload priced one-by-one on the calling thread vs batch-parallel; median of several runs, warm cache.
     */
    private static void scaling(List<BatchPricer.Item> book, BatchPricer bp) {
        System.out.println("\n--- sequential vs parallel batch (warm cache, median of 7 runs, cores="
                + Runtime.getRuntime().availableProcessors() + ") ---");
        System.out.printf("%8s | %14s %14s %12s | %14s %14s %12s%n", "bonds",
                "seq total", "seq avg/bond", "seq bonds/s", "par total", "par avg/bond", "par bonds/s");
        for (int n : new int[]{1, 100, 10_000}) {
            List<BatchPricer.Item> work = new ArrayList<>(n);
            for (int i = 0; i < n; i++) work.add(book.get(i % book.size()));
            double seq = median(7, () -> {
                for (var it : work) bp.priceOrThrow(it);
            });
            double par = median(7, () -> bp.priceAll(work));
            System.out.printf("%,8d | %11.1f us %11.2f us %,12.0f | %11.1f us %11.2f us %,12.0f%n", n,
                    seq / 1e3, seq / 1e3 / n, n / (seq / 1e9), par / 1e3, par / 1e3 / n, n / (par / 1e9));
        }
    }

    private static double median(int runs, Runnable r) {
        r.run();                                                       // one untimed pass
        double[] t = new double[runs];
        for (int i = 0; i < runs; i++) {
            long s0 = System.nanoTime();
            r.run();
            t[i] = System.nanoTime() - s0;
        }
        Arrays.sort(t);
        return t[runs / 2];
    }

    private static long[] timeEach(List<BatchPricer.Item> items, BatchPricer bp) {
        long[] ns = new long[items.size()];
        for (int i = 0; i < ns.length; i++) {
            long s = System.nanoTime();
            bp.priceOrThrow(items.get(i));
            ns[i] = System.nanoTime() - s;
        }
        return ns;
    }

    private static void report(String label, long[] ns) {
        long[] s = ns.clone();
        Arrays.sort(s);
        System.out.printf("%-56s p50=%7.1f us  p95=%7.1f us  p99=%7.1f us  max=%8.1f us%n", label,
                s[(int) (s.length * 0.50)] / 1e3, s[(int) (s.length * 0.95)] / 1e3,
                s[(int) (s.length * 0.99)] / 1e3, s[s.length - 1] / 1e3);
    }

    private static List<BatchPricer.Item> randomItems(int n, long seed) {
        Random r = new Random(seed);
        List<BatchPricer.Item> list = new ArrayList<>(n);
        int[] freqs = {1, 2, 4, 12};
        while (list.size() < n) {
            LocalDate issue = LocalDate.of(2015, 1, 1).plusDays(r.nextInt(3650));
            LocalDate mat = issue.plusMonths(12L * (1 + r.nextInt(30)) + r.nextInt(12)).plusDays(r.nextInt(28));
            double coupon = r.nextInt(5) == 0 ? 0.0 : r.nextInt(1200) / 10000.0;
            BondTerms t = new BondTerms(BigDecimal.valueOf(100), BigDecimal.valueOf(coupon),
                    freqs[r.nextInt(freqs.length)], issue, mat,
                    DayCount.values()[r.nextInt(DayCount.values().length)],
                    BusinessDayConvention.values()[r.nextInt(BusinessDayConvention.values().length)], Set.of());
            long span = java.time.temporal.ChronoUnit.DAYS.between(issue, mat);
            LocalDate settle = issue.plusDays((long) (r.nextDouble() * (span - 1)));
            list.add(new BatchPricer.Item("r" + list.size(), t, settle, 0.01 + r.nextDouble() * 0.14, null));
        }
        return list;
    }

    // ------------------------------------------------------------------ csv

    private static List<BatchPricer.Item> readCsv(Path path) throws Exception {
        List<String> lines = Files.readAllLines(path);
        List<BatchPricer.Item> items = new ArrayList<>();
        for (int n = 1; n < lines.size(); n++) {          // line 0 is the header
            String line = lines.get(n);
            if (line.isBlank()) continue;
            try {
                String[] c = line.split(",");
                BondTerms t = new BondTerms(new BigDecimal(c[1].trim()), new BigDecimal(c[2].trim()),
                        Integer.parseInt(c[3].trim()), LocalDate.parse(c[4].trim()), LocalDate.parse(c[5].trim()),
                        DayCount.valueOf(c[6].trim()), BusinessDayConvention.valueOf(c[7].trim()), Set.of());
                double v = Double.parseDouble(c[10].trim());
                boolean isYield = c[9].trim().equals("YIELD");
                items.add(new BatchPricer.Item(c[0].trim(), t, LocalDate.parse(c[8].trim()),
                        isYield ? v : null, isYield ? null : v));
            } catch (Exception e) {                        // bad row: report it and keep going
                String reason = e instanceof PricingException pe ? "[field: " + pe.field() + "] " + pe.getMessage()
                        : e.getClass().getSimpleName() + ": " + e.getMessage();
                System.out.println("skipped line " + (n + 1) + ": " + reason);
            }
        }
        return items;
    }
}