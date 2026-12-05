package com.yubi.bond;

import com.yubi.bond.core.BatchPricer;
import com.yubi.bond.core.CsvMarketDataProvider;
import com.yubi.bond.core.ElasticityAnalyzer;
import com.yubi.bond.core.MarketDataPricer;
import com.yubi.bond.core.PricingEngine;
import com.yubi.bond.core.RiskAnalyzer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class BondEngineApplication {

    public static void main(String[] args) {
        SpringApplication.run(BondEngineApplication.class, args);
    }

    // The core package stays Spring-free; beans are wired here only.
    @Bean PricingEngine pricingEngine() { return new PricingEngine(); }
    @Bean BatchPricer batchPricer(PricingEngine e) { return new BatchPricer(e); }
    @Bean ElasticityAnalyzer elasticityAnalyzer(PricingEngine e) { return new ElasticityAnalyzer(e); }
    @Bean RiskAnalyzer riskAnalyzer(PricingEngine e) { return new RiskAnalyzer(e); }

    /** CSV-backed market data. Swap this bean for a live provider later; nothing else changes. */
    @Bean CsvMarketDataProvider marketDataProvider(@Value("${market.data.path:data/market_data.csv}") String path) {
        Path p = Path.of(path);
        return Files.exists(p)
                ? CsvMarketDataProvider.fromFile(p)
                : new CsvMarketDataProvider(List.of("bond_id,yield,clean_price,observed_at,source"));
    }

    @Bean MarketDataPricer marketDataPricer(CsvMarketDataProvider provider, PricingEngine e) {
        return new MarketDataPricer(provider, e);
    }
}
