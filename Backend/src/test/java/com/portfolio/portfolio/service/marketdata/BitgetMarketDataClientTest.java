package com.portfolio.portfolio.service.marketdata;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withBadRequest;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class BitgetMarketDataClientTest {
  private static final String TICKER_URL =
      "https://api.bitget.com/api/v2/mix/market/ticker?symbol=%s&productType=USDT-FUTURES";

  private final RestClient.Builder builder = RestClient.builder();
  private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
  private final BitgetMarketDataClient client =
      new BitgetMarketDataClient(builder, "https://api.bitget.com");

  @Test
  void readsLastPriceOfUsdtPerpetual() {
    server
        .expect(requestTo(TICKER_URL.formatted("BTCUSDT")))
        .andRespond(
            withSuccess(
                """
                {"code":"00000","msg":"success","requestTime":1795720859885,
                 "data":[{"symbol":"BTCUSDT","lastPr":"60575.2","askPr":"60575.3",
                          "bidPr":"60575.2","markPrice":"60575.2","fundingRate":"0.000028"}]}
                """,
                MediaType.APPLICATION_JSON));

    assertEquals(new BigDecimal("60575.2"), client.lastPrice("BTCUSDT").orElseThrow());
    server.verify();
  }

  @Test
  void returnsEmptyForSymbolsBitgetDoesNotList() {
    server
        .expect(requestTo(TICKER_URL.formatted("FOOUSDT")))
        .andRespond(
            withBadRequest()
                .contentType(MediaType.APPLICATION_JSON)
                .body(
                    """
                    {"code":"40034","msg":"Parameter FOOUSDT does not exist",
                     "requestTime":1795720860350,"data":null}
                    """));

    assertTrue(client.lastPrice("FOOUSDT").isEmpty());
    server.verify();
  }

  @Test
  void mapsAlertInstrumentsToUsdtPerpetualSymbols() {
    assertEquals(Optional.of("BTCUSDT"), BitgetMarketDataClient.usdtPerpetualSymbol("BTC/USDT"));
    assertEquals(Optional.of("BTCUSDT"), BitgetMarketDataClient.usdtPerpetualSymbol("BTCUSDT"));
    assertEquals(Optional.of("ETHUSDT"), BitgetMarketDataClient.usdtPerpetualSymbol("eth-usdt"));
    assertTrue(BitgetMarketDataClient.usdtPerpetualSymbol("EUR/USD").isEmpty());
    assertTrue(BitgetMarketDataClient.usdtPerpetualSymbol("USDT").isEmpty());
  }
}
