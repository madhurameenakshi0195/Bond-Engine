package com.yubi.bond;

import com.yubi.bond.core.*;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.*;

public final class Demo {
    public static void main(String[] args) throws Exception {
        Path csv = Path.of(args.length > 0 ? args[0] : "data/sample_bonds.csv");
        List<BatchPricer.Item> items = readCsv(csv);
        PricingEngine engine = new PricingEngine();
        BatchPricer batch = new BatchPricer(engine);

        System.out.println("=== Sample evaluation: " + items.size() + " bonds from " + csv + " ===");
        System.out.printf("%-36s %12s %12s %10s %9s %8s %9s%n",
                "id", "clean/100", "dirty/100", "accrued", "YTM %", "ModDur", "Convex");
        for (BatchPricer.Outcome o : batch.priceAll(items)) {
            if (o.error() != null) {
                System.out.printf("%-36s  REJECTED: %s%n", o.id(), o.error());
            } else {
                PricingResult r = o.result();
                System.out.printf("%-36s %12s %12s %10s %9.4f %8.4f %9.3f%n", o.id(),
                        r.cleanPrice().setScale(4, java.math.RoundingMode.HALF_EVEN),
                        r.dirtyPrice().setScale(4, java.math.RoundingMode.HALF_EVEN),
                        r.accruedInterest().setScale(4, java.math.RoundingMode.HALF_EVEN),
                        r.yieldToMaturity() * 100, r.modifiedDuration(), r.convexity());
            }
        }

        BatchPricer.Item first = items.get(0);
        System.out.println("\n=== Cash-flow schedule for " + first.id() + " ===");
        for (Period p : engine.schedule(first.terms())) {
            System.out.printf("%s -> %s  pay %s  coupon %s  principal %s%n", p.accrualStart(), p.accrualEnd(),
                    p.paymentDate(), p.couponAmount().setScale(4, java.math.RoundingMode.HALF_EVEN),
                    p.principal().setScale(2, java.math.RoundingMode.HALF_EVEN));
        }
        benchmark();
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
        for (String line : lines.subList(1, lines.size())) {
            if (line.isBlank()) continue;
            String[] c = line.split(",");
            BondTerms t = new BondTerms(new BigDecimal(c[1]), new BigDecimal(c[2]), Integer.parseInt(c[3]),
                    LocalDate.parse(c[4]), LocalDate.parse(c[5]), DayCount.valueOf(c[6]),
                    BusinessDayConvention.valueOf(c[7]), Set.of());
            double v = Double.parseDouble(c[10]);
            boolean isYield = c[9].equals("YIELD");
            items.add(new BatchPricer.Item(c[0], t, LocalDate.parse(c[8]), isYield ? v : null, isYield ? null : v));
        }
        return items;
    }
}
