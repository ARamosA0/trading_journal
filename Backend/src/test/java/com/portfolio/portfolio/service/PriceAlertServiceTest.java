package com.portfolio.portfolio.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.portfolio.portfolio.entity.PriceAlert;
import com.portfolio.portfolio.entity.PriceAlertDirection;
import com.portfolio.portfolio.entity.PriceAlertStatus;
import com.portfolio.portfolio.entity.User;
import com.portfolio.portfolio.repository.PriceAlertRepository;
import com.portfolio.portfolio.repository.UserRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PriceAlertServiceTest {
  @Mock private PriceAlertRepository alertRepository;

  @Mock private UserRepository userRepository;

  @InjectMocks private PriceAlertService alertService;

  @Test
  void marketPricesEvaluateActiveAlertsOfEveryUser() {
    PriceAlert reached = alert("01JUSERA", "BTC/USDT", PriceAlertDirection.ABOVE, "60000");
    PriceAlert notReached = alert("01JUSERB", "BTC/USDT", PriceAlertDirection.BELOW, "50000");
    PriceAlert withoutPrice = alert("01JUSERA", "EUR/USD", PriceAlertDirection.ABOVE, "1.1");
    when(alertRepository.findByStatus(PriceAlertStatus.ACTIVE))
        .thenReturn(List.of(reached, notReached, withoutPrice));
    when(alertRepository.save(any(PriceAlert.class))).thenAnswer(call -> call.getArgument(0));

    alertService.applyMarketPrices(Map.of("BTC/USDT", new BigDecimal("60575.2")));

    assertEquals(PriceAlertStatus.TRIGGERED, reached.getStatus());
    assertNotNull(reached.getTriggeredAt());
    assertEquals("60575.20000", reached.getCurrentPrice().toPlainString());
    assertEquals(PriceAlertStatus.ACTIVE, notReached.getStatus());
    assertEquals("60575.20000", notReached.getCurrentPrice().toPlainString());
    assertEquals(PriceAlertStatus.ACTIVE, withoutPrice.getStatus());
    assertNull(withoutPrice.getCurrentPrice());
  }

  @Test
  void listsDistinctInstrumentsOfActiveAlerts() {
    when(alertRepository.findByStatus(PriceAlertStatus.ACTIVE))
        .thenReturn(
            List.of(
                alert("01JUSERA", "BTC/USDT", PriceAlertDirection.ABOVE, "60000"),
                alert("01JUSERB", "BTC/USDT", PriceAlertDirection.BELOW, "50000"),
                alert("01JUSERA", "EUR/USD", PriceAlertDirection.ABOVE, "1.1")));

    assertEquals(Set.of("BTC/USDT", "EUR/USD"), alertService.activeInstruments());
  }

  private PriceAlert alert(
      String userId, String instrument, PriceAlertDirection direction, String target) {
    PriceAlert alert = new PriceAlert();
    alert.setId(userId + instrument + direction);
    alert.setUser(User.builder().id(userId).email(userId + "@example.com").build());
    alert.setInstrument(instrument);
    alert.setDirection(direction);
    alert.setTarget(new BigDecimal(target));
    alert.setStatus(PriceAlertStatus.ACTIVE);
    return alert;
  }
}
