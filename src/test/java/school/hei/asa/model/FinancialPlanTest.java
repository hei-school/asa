package school.hei.asa.model;

import static gen.patrimoine.modele.Devise.MGA;
import static org.junit.jupiter.api.Assertions.assertEquals;

import gen.patrimoine.modele.Argent;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class FinancialPlanTest {

  private static final YearMonth JAN = YearMonth.of(2026, 1);
  private static final YearMonth FEB = YearMonth.of(2026, 2);
  private static final YearMonth MAR = YearMonth.of(2026, 3);
  private static final YearMonth DEC = YearMonth.of(2026, 12);

  @Test
  void cumulative_sums_months_from_the_first() {
    var planned = perMonth(100);
    var executed = perMonth(60);
    executed.put(FEB, new Argent(160, MGA));

    var financialPlan = new FinancialPlan(planned, executed, Map.of());

    assertEquals(new Argent(100, MGA), financialPlan.getYearToDatePlannedCost().get(JAN));
    assertEquals(new Argent(300, MGA), financialPlan.getYearToDatePlannedCost().get(MAR));
    assertEquals(new Argent(1_200, MGA), financialPlan.getYearToDatePlannedCost().get(DEC));
    assertEquals(new Argent(280, MGA), financialPlan.getYearToDateExecutedCost().get(MAR));
    assertEquals(new Argent(40, MGA), financialPlan.getYearToDateDifferenceFromPlanned().get(JAN));
    assertEquals(new Argent(-20, MGA), financialPlan.getYearToDateDifferenceFromPlanned().get(FEB));
    assertEquals(new Argent(20, MGA), financialPlan.getYearToDateDifferenceFromPlanned().get(MAR));
  }

  private static Map<YearMonth, Argent> perMonth(double amount) {
    var map = new LinkedHashMap<YearMonth, Argent>();
    for (int m = 1; m <= 12; m++) {
      map.put(YearMonth.of(2026, m), new Argent(amount, MGA));
    }
    return map;
  }
}
