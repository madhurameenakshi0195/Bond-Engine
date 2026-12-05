package com.yubi.bond.api;

import com.yubi.bond.core.*;
import java.time.LocalDate;
import java.util.List;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class BondController {
    static final int MAX_BATCH = 100_000;

    public record ElasticityRequest(BondTerms terms, LocalDate settlement, double baseYield,
                                    double newYield, double baseQuantity, double demandElasticity) {}

    /** Same as a price request, plus optional yield shifts in basis points (default -100, -50, +50, +100). */
    public record RiskRequest(BondTerms terms, LocalDate settlement, Double yield, Double cleanPrice,
                              List<Integer> shiftsBps) {}

    public record MarketPriceRequest(String bondId, BondTerms terms, LocalDate settlement) {}

    public record MarketQuotes(List<MarketQuote> quotes, int rowsRead, List<CsvMarketDataProvider.Rejected> rejectedRows) {}

    private final PricingEngine engine;
    private final BatchPricer batch;
    private final ElasticityAnalyzer elasticity;
    private final RiskAnalyzer risk;
    private final MarketDataPricer market;

    public BondController(PricingEngine engine, BatchPricer batch, ElasticityAnalyzer elasticity,
                          RiskAnalyzer risk, MarketDataPricer market) {
        this.engine = engine;
        this.batch = batch;
        this.elasticity = elasticity;
        this.risk = risk;
        this.market = market;
    }

    /** Body: {terms, settlement, yield | cleanPrice}. Exactly one of yield / cleanPrice. */
    @PostMapping("/price")
    public PricingResult price(@RequestBody BatchPricer.Item item) {
        return batch.priceOrThrow(item);
    }

    /** Body: array of items. Per-item errors are returned in place; they never fail the batch. */
    @PostMapping("/price/batch")
    public List<BatchPricer.Outcome> priceBatch(@RequestBody List<BatchPricer.Item> items) {
        if (items.size() > MAX_BATCH)
            throw new PricingException(
                    "items",
                    "batch limited to " + MAX_BATCH + " items"
            );
        return batch.priceAll(items);
    }

    @PostMapping("/schedule")
    public List<Period> schedule(@RequestBody BondTerms terms) {
        return engine.schedule(terms);
    }

    @PostMapping("/elasticity")
    public ElasticityAnalyzer.Scenario elasticity(@RequestBody ElasticityRequest r) {
        return elasticity.simulate(r.terms(), r.settlement(), r.baseYield(), r.newYield(),
                r.baseQuantity(), r.demandElasticity());
    }

    /** DV01 and a full-reprice yield-shift ladder around the bond's yield. */
    @PostMapping("/risk")
    public RiskAnalyzer.Risk risk(@RequestBody RiskRequest r) {
        PricingResult base = batch.priceOrThrow(new BatchPricer.Item(null, r.terms(), r.settlement(), r.yield(), r.cleanPrice()));
        return risk.analyze(r.terms(), r.settlement(), base, r.shiftsBps());
    }

    /** Prices a bond from the latest market observation for bondId. */
    @PostMapping("/market/price")
    public MarketDataPricer.Priced marketPrice(@RequestBody MarketPriceRequest r) {
        return market.price(r.bondId(), r.terms(), r.settlement());
    }

    /** Latest observation of every bond, plus any CSV rows that were rejected and why. */
    @GetMapping("/market/quotes")
    public MarketQuotes marketQuotes() {
        MarketDataProvider p = market.provider();
        if (p instanceof CsvMarketDataProvider csv)
            return new MarketQuotes(csv.latestAll(), csv.rowsRead(), csv.rejected());
        return new MarketQuotes(p.latestAll(), p.latestAll().size(), List.of());
    }
}
