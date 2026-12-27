package fr.mangavoice.app;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Single-order scenario, before tax. Inputs and outputs use the same currency. */
final class Estimate {
    final BigDecimal proceeds, margin, hourly, breakEven;

    Estimate(String price, String cost, String minutes) {
        BigDecimal gross = amount(price);
        BigDecimal expenses = amount(cost);
        if (!minutes.trim().matches("[0-9]{1,5}")) throw new IllegalArgumentException();
        int duration = Integer.parseInt(minutes.trim());
        if (duration < 1) throw new IllegalArgumentException();
        BigDecimal retained = new BigDecimal("0.80");
        proceeds = gross.multiply(retained).setScale(2, RoundingMode.HALF_UP);
        margin = proceeds.subtract(expenses);
        hourly = margin.multiply(BigDecimal.valueOf(60))
                .divide(BigDecimal.valueOf(duration), 2, RoundingMode.HALF_UP);
        breakEven = expenses.divide(retained, 2, RoundingMode.CEILING);
    }

    private static BigDecimal amount(String raw) {
        String value = raw.trim().replace(',', '.');
        if (!value.matches("[0-9]{1,6}(\\.[0-9]{1,2})?")) throw new IllegalArgumentException();
        return new BigDecimal(value);
    }
}
