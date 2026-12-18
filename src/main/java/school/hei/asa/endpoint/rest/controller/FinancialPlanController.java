package school.hei.asa.endpoint.rest.controller;

import static java.time.LocalDate.now;

import java.time.YearMonth;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import school.hei.asa.service.FinancialPlanService;

@Slf4j
@AllArgsConstructor
@Controller
public class FinancialPlanController {

  private final FinancialPlanService financialPlanService;

  @GetMapping(value = "/financial-plan")
  public String financialPlan(
      @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth start,
      @RequestParam(required = false) @DateTimeFormat(pattern = "yyyy-MM") YearMonth end,
      @RequestParam(required = false) String company,
      @RequestParam(required = false) String product,
      Model model) {
    var currentYear = now().getYear();
    var startMonth = start != null ? start : YearMonth.of(currentYear, 1);
    var endMonth = end != null ? end : YearMonth.of(currentYear, 12);
    if (endMonth.isBefore(startMonth)) {
      endMonth = startMonth;
    }

    var companies = financialPlanService.companies();
    var selectedCompany = companies.contains(company) ? company : null;
    var products = financialPlanService.products();
    var selectedProduct = products.contains(product) ? product : null;
    var fp =
        financialPlanService.financialPlan(startMonth, endMonth, selectedCompany, selectedProduct);

    model.addAttribute("startMonth", startMonth.toString());
    model.addAttribute("endMonth", endMonth.toString());
    model.addAttribute("companies", companies);
    model.addAttribute("selectedCompany", selectedCompany);
    model.addAttribute("products", products);
    model.addAttribute("selectedProduct", selectedProduct);
    model.addAttribute("months", fp.months());
    model.addAttribute("plannedCost", fp.plannedCost());
    model.addAttribute("executedCost", fp.executedCost());
    model.addAttribute("differenceFromPlanned", fp.getDifferenceFromPlanned());
    model.addAttribute("koContracts", fp.koContracts());
    model.addAttribute("ytdPlannedCost", fp.getYearToDatePlannedCost());
    model.addAttribute("ytdExecutedCost", fp.getYearToDateExecutedCost());
    model.addAttribute("ytdDifferenceFromPlanned", fp.getYearToDateDifferenceFromPlanned());
    model.addAttribute("executedThrough", executedThrough(startMonth, endMonth));

    return "financial-plan";
  }

  /**
   * Latest month for which executed cost is shown (no future months), or null when the whole range
   * is still in the future.
   */
  private static YearMonth executedThrough(YearMonth start, YearMonth end) {
    var currentMonth = YearMonth.now();
    if (currentMonth.isBefore(start)) {
      return null;
    }
    return currentMonth.isAfter(end) ? end : currentMonth;
  }
}
