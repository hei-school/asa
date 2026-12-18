package school.hei.asa.endpoint.rest.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import gen.patrimoine.modele.Argent;
import gen.patrimoine.modele.Devise;
import java.time.Year;
import java.time.YearMonth;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.ui.Model;
import school.hei.asa.conf.FacadeIT;
import school.hei.asa.model.FinancialPlan;
import school.hei.asa.service.FinancialPlanService;

class FinancialPlanControllerIT extends FacadeIT {

  @Autowired FinancialPlanController subject;

  @MockBean FinancialPlanService financialPlanService;

  Model model;

  private static FinancialPlan zeros(YearMonth start, YearMonth end) {
    Map<YearMonth, Argent> map = new LinkedHashMap<>();
    for (var ym = start; !ym.isAfter(end); ym = ym.plusMonths(1)) {
      map.put(ym, new Argent(0, Devise.MGA));
    }
    return new FinancialPlan(map, map, Map.of());
  }

  @Test
  void passes_date_range_company_and_product_to_service() {
    var start = YearMonth.of(2020, 1);
    var end = YearMonth.of(2020, 6);
    when(financialPlanService.companies()).thenReturn(List.of("HEI", "Numer"));
    when(financialPlanService.products()).thenReturn(List.of("AA", "JC"));
    when(financialPlanService.financialPlan(start, end, "HEI", "JC")).thenReturn(zeros(start, end));

    model = mock(Model.class);
    var viewName = subject.financialPlan(start, end, "HEI", "JC", model);

    verify(financialPlanService).financialPlan(start, end, "HEI", "JC");
    verify(model).addAttribute("companies", List.of("HEI", "Numer"));
    verify(model).addAttribute("selectedCompany", "HEI");
    verify(model).addAttribute("products", List.of("AA", "JC"));
    verify(model).addAttribute("selectedProduct", "JC");
    verify(model).addAttribute("startMonth", "2020-01");
    verify(model).addAttribute("endMonth", "2020-06");
    // whole range is in the past, so executed is shown through the last month
    verify(model).addAttribute("executedThrough", end);
    verify(model).addAttribute(eq("months"), any(List.class));
    verify(model).addAttribute(eq("plannedCost"), any(Map.class));
    verify(model).addAttribute(eq("executedCost"), any(Map.class));
    verify(model).addAttribute(eq("differenceFromPlanned"), any(Map.class));
    verify(model).addAttribute(eq("koContracts"), any(Map.class));
    verify(model).addAttribute(eq("ytdPlannedCost"), any(Map.class));
    verify(model).addAttribute(eq("ytdExecutedCost"), any(Map.class));
    verify(model).addAttribute(eq("ytdDifferenceFromPlanned"), any(Map.class));

    assertEquals("financial-plan", viewName);
  }

  @Test
  void missing_dates_default_to_the_current_year_and_unknown_filters_fall_back_to_all() {
    var year = Year.now().getValue();
    var start = YearMonth.of(year, 1);
    var end = YearMonth.of(year, 12);
    when(financialPlanService.companies()).thenReturn(List.of("HEI", "Numer"));
    when(financialPlanService.products()).thenReturn(List.of("AA", "JC"));
    when(financialPlanService.financialPlan(start, end, null, null)).thenReturn(zeros(start, end));

    model = mock(Model.class);
    subject.financialPlan(null, null, "Unknown", "Nope", model);

    verify(financialPlanService).financialPlan(start, end, null, null);
    verify(model).addAttribute("selectedCompany", null);
    verify(model).addAttribute("selectedProduct", null);
    verify(model).addAttribute("startMonth", start.toString());
    verify(model).addAttribute("endMonth", end.toString());
  }
}
