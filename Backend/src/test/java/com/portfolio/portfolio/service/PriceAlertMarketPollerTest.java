package com.portfolio.portfolio.service;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.portfolio.portfolio.service.marketdata.BitgetMarketDataClient;
import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.client.ResourceAccessException;

@ExtendWith(MockitoExtension.class)
class PriceAlertMarketPollerTest {
  @Mock private PriceAlertService alertService;

  @Mock private BitgetMarketDataClient bitget;

  @InjectMocks private PriceAlertMarketPoller poller;

  @Test
  void requestsEachBitgetSymbolOnceAndSkipsInstrumentsBitgetCannotPrice() {
    BigDecimal price = new BigDecimal("60575.2");
    when(alertService.activeInstruments()).thenReturn(Set.of("BTC/USDT", "BTCUSDT", "EUR/USD"));
    when(bitget.lastPrice("BTCUSDT")).thenReturn(Optional.of(price));

    poller.poll();

    verify(bitget, times(1)).lastPrice(anyString());
    verify(alertService).applyMarketPrices(Map.of("BTC/USDT", price, "BTCUSDT", price));
  }

  @Test
  void doesNotCallBitgetWithoutActiveCryptoAlerts() {
    when(alertService.activeInstruments()).thenReturn(Set.of("EUR/USD"));

    poller.poll();

    verify(bitget, never()).lastPrice(anyString());
    verify(alertService, never()).applyMarketPrices(anyMap());
  }

  @Test
  void skipsTheCycleWhenBitgetIsUnreachable() {
    when(alertService.activeInstruments()).thenReturn(Set.of("BTC/USDT"));
    when(bitget.lastPrice("BTCUSDT")).thenThrow(new ResourceAccessException("timed out"));

    assertDoesNotThrow(poller::poll);

    verify(alertService, never()).applyMarketPrices(anyMap());
  }
}
