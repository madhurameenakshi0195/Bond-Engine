package com.yubi.bond.core;

import static org.junit.jupiter.api.Assertions.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class MarketDataTest {
    private static final String HEADER = "bond_id,yield,clean_price,observed_at,source";
    private static final LocalDate SETTLE = LocalDate.parse("2024-03-12");
    private final PricingEngine engine = new PricingEngine();
    private final BondTerms bond = TestBonds.bond("0.0726", 2, "2023-02-06", "2033-02-06", DayCount.THIRTY_360);

    @Test void latestObservationWinsRegardlessOfLineOrder() {
        var p = new CsvMarketDataProvider(List.of(HEADER,
                "A,0.07,,2024-03-12T09:00:00Z,FEED",
                "A,0.05,,2024-03-10T09:00:00Z,FEED"));          // older, appears later in the file
        assertEquals(0.07, p.latest("A").orElseThrow().yield());
    }

    @Test void badRowsAreSkippedAndReportedWithLineNumbers() {
        var p = new CsvMarketDataProvider(List.of(HEADER,
                "A,0.07,,2024-03-12T09:00:00Z,FEED",
                "B,abc,,2024-03-12T09:00:00Z,FEED",
                "C,,,2024-03-12T09:00:00Z,FEED",
                "D,0.05,,not-a-time,FEED",
                "E,0.05,,2024-03-12T09:00:00Z",
                "F,0.05,-3,2024-03-12T09:00:00Z,FEED"));
        assertEquals(1, p.latestAll().size());
        assertEquals(5, p.rejected().size());
        assertEquals(List.of(3, 4, 5, 6, 7), p.rejected().stream().map(CsvMarketDataProvider.Rejected::line).toList());
        assertEquals(6, p.rowsRead());
    }

    @Test void quotePricesTheBondAndMatchesDirectPricing() {
        var p = new CsvMarketDataProvider(List.of(HEADER, "G,0.0712,,2024-03-12T09:00:00Z,FEED"));
        var priced = new MarketDataPricer(p, engine).price("G", bond, SETTLE);
        assertEquals("yield", priced.basis());
        assertEquals(engine.priceFromYield(bond, SETTLE, 0.0712).cleanPrice(), priced.result().cleanPrice());
        assertEquals("FEED", priced.quote().source());
        assertEquals(Instant.parse("2024-03-12T09:00:00Z"), priced.quote().observedAt());
    }

    @Test void priceQuoteDrivesYieldSolve() {
        var p = new CsvMarketDataProvider(List.of(HEADER, "G,0.01,101.35,2024-03-12T09:00:00Z,DESK"));
        var priced = new MarketDataPricer(p, engine).price("G", bond, SETTLE);
        assertEquals("cleanPrice", priced.basis());                    // price wins when both are present
        assertEquals(101.35, priced.result().cleanPrice().doubleValue(), 1e-6);
    }

    @Test void unknownBondIsACleanFieldError() {
        var p = new CsvMarketDataProvider(List.of(HEADER));
        PricingException e = assertThrows(PricingException.class, () -> new MarketDataPricer(p, engine).price("X", bond, SETTLE));
        assertEquals("bondId", e.field());
    }

    @Test void headerOnlyAndBlankLinesAreFine() {
        var p = new CsvMarketDataProvider(List.of(HEADER, "", "   "));
        assertTrue(p.latestAll().isEmpty());
        assertEquals(0, p.rowsRead());
    }
}
