package com.portfolio.portfolio.service;

import com.portfolio.portfolio.service.marketdata.BitgetMarketDataClient;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;

/** Feeds Bitget prices to active price alerts. HTTP calls run outside any database transaction. */
@Component
@ConditionalOnProperty(
    name = "app.alerts.market-data.enabled",
    havingValue = "true",
    matchIfMissing = true)
@RequiredArgsConstructor
public class PriceAlertMarketPoller {
  private static final Logger LOGGER = LoggerFactory.getLogger(PriceAlertMarketPoller.class);

  private final PriceAlertService alertService;
  private final BitgetMarketDataClient bitget;

  @Scheduled(
      initialDelayString = "${app.alerts.market-data.poll-interval-ms:15000}",
      fixedDelayString = "${app.alerts.market-data.poll-interval-ms:15000}")
  public void poll() {
    Map<String, Optional<BigDecimal>> pricesBySymbol = new HashMap<>();
    Map<String, BigDecimal> pricesByInstrument = new HashMap<>();
    try {
      for (String instrument : alertService.activeInstruments()) {
        BitgetMarketDataClient.usdtPerpetualSymbol(instrument)
            .flatMap(symbol -> pricesBySymbol.computeIfAbsent(symbol, bitget::lastPrice))
            .ifPresent(price -> pricesByInstrument.put(instrument, price));
      }
    } catch (RestClientException exception) {
      LOGGER.warn("Skipping price alert update; Bitget is unavailable: {}", exception.getMessage());
      return;
    }
    if (!pricesByInstrument.isEmpty()) {
      alertService.applyMarketPrices(pricesByInstrument);
    }
  }
}
