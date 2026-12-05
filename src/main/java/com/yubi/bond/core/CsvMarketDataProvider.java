package com.yubi.bond.core;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Reads market observations from CSV with header {@code bond_id,yield,clean_price,observed_at,source}.
 * yield is decimal (0.0712 = 7.12%), clean_price is per 100 of face, observed_at is ISO-8601 UTC
 * (e.g. 2024-03-11T10:30:00Z). Either yield or clean_price may be blank, not both.
 *
 * A bad row never fails the load: it is skipped and reported through {@link #rejected()} with its line number.
 * When a bond has several rows, the one with the latest observed_at wins (later line wins a tie).
 */
public final class CsvMarketDataProvider implements MarketDataProvider {

    public record Rejected(int line, String reason, String raw) {}

    private final Map<String, MarketQuote> latest = new HashMap<>();
    private final List<Rejected> rejected = new ArrayList<>();
    private int rowsRead;

    public static CsvMarketDataProvider fromFile(Path path) {
        try {
            return new CsvMarketDataProvider(Files.readAllLines(path));
        } catch (IOException e) {
            throw new PricingException(
                    "marketData",
                    "market data file could not be read: " + path
            );
        }
    }

    public CsvMarketDataProvider(List<String> lines) {
        for (int i = 1; i < lines.size(); i++) {                       // line 0 is the header
            String raw = lines.get(i);
            if (raw.isBlank()) continue;
            rowsRead++;
            try {
                MarketQuote q = parse(raw);
                latest.merge(q.bondId(), q, (old, neu) -> neu.observedAt().isBefore(old.observedAt()) ? old : neu);
            } catch (RuntimeException e) {
                rejected.add(new Rejected(i + 1, e.getMessage(), raw));
            }
        }
    }

    private static MarketQuote parse(String raw) {
        String[] c = raw.split(",", -1);
        if (c.length != 5) {
            throw new PricingException(
                    "marketData",
                    "expected 5 columns, found " + c.length
            );
        }
        try {
            return new MarketQuote(c[0], number(c[1], "yield"), number(c[2], "clean_price"),
                    Instant.parse(c[3].trim()), c[4]);
        } catch (java.time.format.DateTimeParseException e) {
            throw new PricingException("observedAt", "observed_at is not an ISO-8601 instant: " + c[3].trim());
        }
    }

    private static Double number(String s, String name) {
        if (s.isBlank()) return null;
        try {
            return Double.valueOf(s.trim());
        } catch (NumberFormatException e) {
            throw new PricingException(name, name + " is not a number: " + s.trim());
        }
    }

    @Override public Optional<MarketQuote> latest(String bondId) {
        return bondId == null ? Optional.empty() : Optional.ofNullable(latest.get(bondId.trim()));
    }

    @Override public List<MarketQuote> latestAll() {
        return latest.values().stream().sorted(Comparator.comparing(MarketQuote::bondId)).toList();
    }

    public List<Rejected> rejected() { return List.copyOf(rejected); }

    public int rowsRead() { return rowsRead; }
}
