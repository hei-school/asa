package school.hei.asa.model;

import static java.time.LocalDate.now;
import static java.util.stream.Collectors.joining;

import gen.patrimoine.modele.Argent;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import school.hei.asa.model.contract.Contract;

public record FinancialPlan(
    Map<YearMonth, Argent> plannedCost,
    Map<YearMonth, Argent> executedCost,
    Map<Contract, Exception> koContracts) {

  /** Months covered, in order. */
  public List<YearMonth> months() {
    return new ArrayList<>(plannedCost.keySet());
  }

  @Override
  public String toString() {
    var diff = getDifferenceFromPlanned();
    var sb = new StringBuilder();
    for (var month : plannedCost.keySet()) {
      sb.append(
          String.format(
              "%s: planned=%s executed=%s diff=%s%n",
              month,
              plannedCost.get(month).ppMontant(),
              executedCost.get(month).ppMontant(),
              diff.get(month).ppMontant()));
    }
    sb.append("koContracts = ").append(pp(koContracts));
    return sb.toString();
  }

  private String pp(Map<Contract, Exception> koContracts) {
    return koContracts.keySet().stream()
        .map(
            c ->
                String.format(
                    "[%s,%s] %s",
                    c.worker().name(), c.entranceInstant(), koContracts.get(c).getMessage()))
        .collect(joining(", "));
  }

  public Map<YearMonth, Argent> getDifferenceFromPlanned() {
    var mapOfDiff = new LinkedHashMap<YearMonth, Argent>();
    for (var month : plannedCost.keySet()) {
      mapOfDiff.put(month, plannedCost.get(month).minus(executedCost.get(month), now()));
    }
    return mapOfDiff;
  }

  /** Planned cost accumulated from the first month up to each month (included). */
  public Map<YearMonth, Argent> getYearToDatePlannedCost() {
    return yearToDate(plannedCost);
  }

  /** Executed cost accumulated from the first month up to each month (included). */
  public Map<YearMonth, Argent> getYearToDateExecutedCost() {
    return yearToDate(executedCost);
  }

  /** Difference from planned, accumulated from the first month up to each month (included). */
  public Map<YearMonth, Argent> getYearToDateDifferenceFromPlanned() {
    return yearToDate(getDifferenceFromPlanned());
  }

  private static Map<YearMonth, Argent> yearToDate(Map<YearMonth, Argent> perMonth) {
    var yearToDate = new LinkedHashMap<YearMonth, Argent>();
    Argent runningTotal = null;
    for (var month : perMonth.keySet()) {
      var monthAmount = perMonth.get(month);
      runningTotal = runningTotal == null ? monthAmount : runningTotal.add(monthAmount, now());
      yearToDate.put(month, runningTotal);
    }
    return yearToDate;
  }
}
