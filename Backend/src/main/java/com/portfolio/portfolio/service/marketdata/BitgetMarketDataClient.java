package com.portfolio.portfolio.service.marketdata;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

/** Reads public, keyless prices of Bitget USDT-margined perpetual futures. */
@Component
public class BitgetMarketDataClient {
  private static final String SUCCESS = "00000";
  private static final String USDT = "USDT";
  private static final Duration TIMEOUT = Duration.ofSeconds(5);

  private final RestClient restClient;

  @Autowired
  public BitgetMarketDataClient(
      @Value("${app.alerts.market-data.bitget-url:https://api.bitget.com}") String baseUrl) {
    this(RestClient.builder().requestFactory(timeouts()), baseUrl);
  }

  BitgetMarketDataClient(RestClient.Builder builder, String baseUrl) {
    this.restClient = builder.baseUrl(baseUrl).build();
  }

  /** "BTC/USDT", "btc-usdt" and "BTCUSDT" map to BTCUSDT; instruments not quoted in USDT do not. */
  public static Optional<String> usdtPerpetualSymbol(String instrument) {
    String symbol = instrument.toUpperCase(Locale.ROOT).replaceAll("[^A-Z0-9]", "");
    return symbol.endsWith(USDT) && symbol.length() > USDT.length()
        ? Optional.of(symbol)
        : Optional.empty();
  }

  /**
   * Last traded price, or empty when Bitget does not list the symbol. Network failures, rate
   * limits and server errors propagate as {@link org.springframework.web.client.RestClientException}.
   */
  public Optional<BigDecimal> lastPrice(String symbol) {
    TickerResponse response;
    try {
      response =
          restClient
              .get()
              .uri(
                  uri ->
                      uri.path("/api/v2/mix/market/ticker")
                          .queryParam("symbol", symbol)
                          .queryParam("productType", "USDT-FUTURES")
                          .build())
              .retrieve()
              .body(TickerResponse.class);
    } catch (HttpClientErrorException.BadRequest unknownSymbol) {
      return Optional.empty();
    }
    if (response == null || !SUCCESS.equals(response.code()) || response.data() == null) {
      return Optional.empty();
    }
    return response.data().stream()
        .filter(ticker -> symbol.equals(ticker.symbol()) && ticker.lastPr() != null)
        .map(ticker -> new BigDecimal(ticker.lastPr()))
        .findFirst();
  }

  private static SimpleClientHttpRequestFactory timeouts() {
    SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
    factory.setConnectTimeout(TIMEOUT);
    factory.setReadTimeout(TIMEOUT);
    return factory;
  }

  @JsonIgnoreProperties(ignoreUnknown = true)
  record TickerResponse(String code, List<Ticker> data) {}

  @JsonIgnoreProperties(ignoreUnknown = true)
  record Ticker(String symbol, String lastPr) {}
}
