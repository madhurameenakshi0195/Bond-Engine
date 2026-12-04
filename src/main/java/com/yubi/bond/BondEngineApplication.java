package com.yubi.bond;

import com.yubi.bond.core.BatchPricer;
import com.yubi.bond.core.ElasticityAnalyzer;
import com.yubi.bond.core.PricingEngine;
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
}
