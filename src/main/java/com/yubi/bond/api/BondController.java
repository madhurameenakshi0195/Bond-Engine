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

    private final PricingEngine engine;
    private final BatchPricer batch;
    private final ElasticityAnalyzer elasticity;

    public BondController(PricingEngine engine, BatchPricer batch, ElasticityAnalyzer elasticity) {
        this.engine = engine;
        this.batch = batch;
        this.elasticity = elasticity;
    }


    @PostMapping("/price")
    public PricingResult price(@RequestBody BatchPricer.Item item) {
        return batch.priceOrThrow(item);
    }

    @PostMapping("/price/batch")
    public List<BatchPricer.Outcome> priceBatch(@RequestBody List<BatchPricer.Item> items) {
        if (items.size() > MAX_BATCH) throw new PricingException("batch limited to " + MAX_BATCH + " items");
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
}
