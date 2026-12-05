package com.yubi.bond.core;

import java.util.List;
import java.util.Optional;

/**
 * Source of market observations. Today: {@link CsvMarketDataProvider}. A live feed would implement the same
 * two methods; nothing else in the engine changes.
 */
public interface MarketDataProvider {
    /** The most recent observation for the bond (by observation timestamp), if any. */
    Optional<MarketQuote> latest(String bondId);

    /** The most recent observation of every known bond, ordered by bond id. */
    List<MarketQuote> latestAll();
}
