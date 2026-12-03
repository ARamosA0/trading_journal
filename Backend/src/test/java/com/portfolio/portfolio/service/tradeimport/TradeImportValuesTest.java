package com.portfolio.portfolio.service.tradeimport;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.api.Test;

class TradeImportValuesTest {

  @Test
  void parsesUnambiguousDecimalAndGroupingSeparators() {
    assertEquals("1.5", decimal("1,5"));
    assertEquals("0.123", decimal("0,123"));
    assertEquals("1.2345", decimal("1,2345"));
    assertEquals("1234.56", decimal("1.234,56"));
    assertEquals("1234.56", decimal("1,234.56"));
    assertEquals("1234567", decimal("1,234,567"));
    assertEquals("-15.125", decimal("-15.125"));
  }

  @Test
  void rejectsLoneCommaFollowedByThreeDigitsInsteadOfGuessing() {
    ImportTableRow row = new ImportTableRow(5, Map.of("size", "1,234"));

    TradeImportRowException exception =
        assertThrows(
            TradeImportRowException.class, () -> TradeImportValues.requiredDecimal(row, "Size"));

    assertTrue(exception.getMessage().startsWith("Row 5: Size value 1,234 is ambiguous"));
  }

  private String decimal(String value) {
    return TradeImportValues.requiredDecimal(new ImportTableRow(2, Map.of("size", value)), "Size")
        .toPlainString();
  }
}
