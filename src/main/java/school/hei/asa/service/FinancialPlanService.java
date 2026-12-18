package school.hei.asa.service;

import static gen.patrimoine.modele.Devise.MGA;
import static java.util.Comparator.comparing;
import static java.util.stream.Collectors.groupingBy;
import static java.util.stream.Collectors.toMap;

import gen.patrimoine.cas.Cas;
import gen.patrimoine.modele.Argent;
import jakarta.transaction.Transactional;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;
import school.hei.asa.model.BankAccount;
import school.hei.asa.model.FinancialPlan;
import school.hei.asa.model.InvoiceForm;
import school.hei.asa.model.MissionExecution;
import school.hei.asa.model.Product;
import school.hei.asa.model.contract.Contract;
import school.hei.asa.model.contract.cas.ContractsToCasSet;
import school.hei.asa.repository.BankAccountRepository;
import school.hei.asa.repository.ContractRepository;
import school.hei.asa.repository.MissionExecutionRepository;
import school.hei.asa.repository.ProductRepository;
import school.hei.asa.repository.WorkerRepository;

@AllArgsConstructor
@Service
public class FinancialPlanService {

  private final ContractRepository contractRepository;
  private final InvoiceService invoiceService;
  private final WorkerRepository workerRepository;
  private final BankAccountRepository bankAccountRepository;
  private final MissionExecutionRepository missionExecutionRepository;
  private final MissionService missionService;
  private final ProductRepository productRepository;

  @Transactional
  public FinancialPlan financialPlan(int year) {
    return financialPlan(year, null, null);
  }

  @Transactional
  public FinancialPlan financialPlan(int year, String company) {
    return financialPlan(year, company, null);
  }

  @Transactional
  public FinancialPlan financialPlan(int year, String company, String product) {
    return financialPlan(YearMonth.of(year, 1), YearMonth.of(year, 12), company, product);
  }

  /**
   * @param start first month covered (included)
   * @param end last month covered (included)
   * @param company only contracts signed by this company are counted; null counts all contracts
   * @param product executed cost is prorated to this product's declared days; null counts all
   *     products. Planned cost has no product dimension, so it is left unchanged (the view blanks
   *     it out when a product is selected).
   */
  @Transactional
  public FinancialPlan financialPlan(
      YearMonth start, YearMonth end, String company, String product) {
    var months = monthsBetween(start, end);
    Predicate<Contract> isOfCompany = c -> company == null || company.equals(c.company());
    var contracts =
        contractRepository.findByYearBetween(start.getYear(), end.getYear() + 1).stream()
            .filter(isOfCompany)
            .toList();
    var contractsToCasSet = new ContractsToCasSet();
    contractsToCasSet.apply(new HashSet<>(contracts));
    return new FinancialPlan(
        mapOfCosts(months, contractsToCasSet.getCompanyCas()),
        mapOfExecuted(months, company, isOfCompany, product),
        contractsToCasSet.getKoContracts());
  }

  private static List<YearMonth> monthsBetween(YearMonth start, YearMonth end) {
    var months = new ArrayList<YearMonth>();
    for (var ym = start; !ym.isAfter(end); ym = ym.plusMonths(1)) {
      months.add(ym);
    }
    return months;
  }

  /** Companies that signed at least one contract, sorted. */
  public List<String> companies() {
    return contractRepository.findAll().stream()
        .map(Contract::company)
        .filter(Objects::nonNull)
        .distinct()
        .sorted()
        .toList();
  }

  /** Product codes, sorted. */
  public List<String> products() {
    return productRepository.findAll().stream()
        .map(Product::code)
        .filter(Objects::nonNull)
        .distinct()
        .sorted()
        .toList();
  }

  private Map<YearMonth, Argent> mapOfCosts(List<YearMonth> months, Cas companyCas) {
    var map = new LinkedHashMap<YearMonth, Argent>();

    var patrimoine = companyCas.patrimoine();
    for (var month : months) {
      var startDate = month.atDay(1);
      var endDate = month.plusMonths(1).atDay(1);
      var patrimoineAtEnd = patrimoine.projectionFuture(endDate);
      var patrimoineAtStart = patrimoine.projectionFuture(startDate);
      var plannedCost =
          patrimoineAtEnd
              .getValeurComptable()
              .minus(patrimoineAtStart.getValeurComptable(), endDate);
      map.put(
          month,
          new Argent(Math.abs(Double.parseDouble(plannedCost.ppMontant())), plannedCost.devise()));
    }

    return map;
  }

  private Map<YearMonth, Argent> mapOfExecuted(
      List<YearMonth> months, String company, Predicate<Contract> isOfCompany, String product) {
    var map = new LinkedHashMap<YearMonth, Argent>();
    if (months.isEmpty()) {
      return map;
    }
    var workers = workerRepository.findAll();

    var allContracts = contractRepository.findAll();
    var contractsByWorker = allContracts.stream().collect(groupingBy(Contract::worker));

    var allBankAccounts = bankAccountRepository.findAll();
    var bankAccountByWorkerCode =
        allBankAccounts.stream()
            .collect(toMap(BankAccount::worker, Function.identity(), (a, b) -> a));

    var rangeStart = months.get(0).atDay(1);
    var rangeEnd = months.get(months.size() - 1).atEndOfMonth();
    var allMissionExecutions =
        missionExecutionRepository.missionExecutionsByDateBetweenAllWorkers(rangeStart, rangeEnd);
    var missionExecutionsByWorker =
        allMissionExecutions.stream().collect(groupingBy(MissionExecution::worker));

    for (YearMonth yearMonth : months) {
      var amount =
          workers.stream()
              .map(
                  worker -> {
                    var invoiceForm =
                        new InvoiceForm(
                            UUID.randomUUID().toString(),
                            yearMonth,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null,
                            null);
                    var workerContracts =
                        contractsByWorker.getOrDefault(worker, List.of()).stream()
                            .filter(contract -> contract.overlaps(yearMonth))
                            .filter(isOfCompany)
                            .sorted(comparing(Contract::entranceInstant, Comparator.reverseOrder()))
                            .toList();
                    if (company != null && workerContracts.isEmpty()) {
                      return BigDecimal.ZERO;
                    }
                    var workerMissionExecutions =
                        missionExecutionsByWorker.getOrDefault(worker, List.of()).stream()
                            // work done under another company's contract is not ours to pay
                            .filter(
                                me ->
                                    company == null
                                        || workerContracts.stream()
                                            .anyMatch(c -> c.covers(me.date())))
                            .toList();
                    var bankAccount = bankAccountByWorkerCode.get(worker);
                    var fullPay =
                        invoiceService
                            .extractInvoiceData(
                                invoiceForm, workerContracts, workerMissionExecutions, bankAccount)
                            .total();
                    if (fullPay == null || product == null) {
                      return fullPay;
                    }
                    // Attribute the worker's pay to the product by its share of declared paid days.
                    // Linear for contractors; prorates the monthly salary for full-time employees.
                    var monthExecutions =
                        workerMissionExecutions.stream()
                            .filter(me -> YearMonth.from(me.date()).equals(yearMonth))
                            .toList();
                    var totalDays = paidDays(monthExecutions, null);
                    if (totalDays == 0) {
                      return BigDecimal.ZERO;
                    }
                    var productDays = paidDays(monthExecutions, product);
                    return fullPay
                        .multiply(BigDecimal.valueOf(productDays))
                        .divide(BigDecimal.valueOf(totalDays), 2, RoundingMode.HALF_UP);
                  })
              .map(a -> a == null ? BigDecimal.ZERO : a)
              .reduce(BigDecimal.ZERO, BigDecimal::add);

      map.put(
          yearMonth,
          amount.compareTo(BigDecimal.ZERO) == 0
              ? new Argent(0, MGA)
              : new Argent(Math.abs(amount.doubleValue()), MGA));
    }
    return map;
  }

  /**
   * Declared paid days (unpaid care excluded, as for invoicing) in {@code executions}, limited to
   * missions of {@code product} when it is non-null.
   */
  private double paidDays(List<MissionExecution> executions, String product) {
    return executions.stream()
        .filter(me -> !missionService.isUnpaidCare(me))
        .filter(me -> product == null || product.equals(me.mission().product().code()))
        .mapToDouble(MissionExecution::dayPercentage)
        .sum();
  }
}
