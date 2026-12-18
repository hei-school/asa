package school.hei.asa.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static school.hei.asa.model.contract.ContractType.fullTimeEmployee;
import static school.hei.asa.model.contract.ContractType.studentContractor;
import static school.hei.asa.model.contract.cas.ContractToCasTest.JAN1_2026;
import static school.hei.asa.model.contract.cas.ContractToCasTest.studentContract;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.mock.mockito.MockBean;
import school.hei.asa.conf.FacadeIT;
import school.hei.asa.model.InvoiceForm;
import school.hei.asa.model.Mission;
import school.hei.asa.model.MissionExecution;
import school.hei.asa.model.Product;
import school.hei.asa.model.Worker;
import school.hei.asa.model.contract.Contract;
import school.hei.asa.model.contract.ContractLevel;
import school.hei.asa.repository.BankAccountRepository;
import school.hei.asa.repository.ContractRepository;
import school.hei.asa.repository.MissionExecutionRepository;
import school.hei.asa.repository.WorkerRepository;

class FinancialPlanServiceIT extends FacadeIT {

  @Autowired FinancialPlanService subject;

  @MockBean ContractRepository contractRepository;
  @MockBean InvoiceService invoiceService;
  @MockBean WorkerRepository workerRepository;
  @MockBean BankAccountRepository bankAccountRepository;
  @MockBean MissionExecutionRepository missionExecutionRepository;
  @MockBean MissionService missionService;

  private static final double FTE_MONTHLY_PAY = 300_000d;

  @Test
  void generate_financial_plan_successfully() {
    int testYear = 2026;
    var yearStart = LocalDate.of(testYear, 1, 1);
    var yearEnd = LocalDate.of(testYear, 12, 31);

    var missionWorker =
        new Worker(
            "W-101",
            "Test Worker",
            "worker@example.com",
            "Full Worker Name",
            "address",
            "random city",
            "nif",
            "stat",
            null,
            null);

    var fteWorker =
        new Worker(
            "W-102",
            "FTE Worker",
            "fte.worker@example.com",
            "Full Time Worker Name",
            "address",
            "random city",
            "nif",
            "stat",
            null,
            null);

    var fteContract =
        new Contract(
            fteWorker,
            "jobTitle",
            new ContractLevel("level", fullTimeEmployee, FTE_MONTHLY_PAY, null, null),
            JAN1_2026.atStartOfDay(ZoneId.systemDefault()).toInstant(),
            null,
            null,
            "company",
            "contractBucketKey");

    when(contractRepository.findByYearBetween(testYear, testYear + 1))
        .thenReturn(List.of(studentContract(JAN1_2026, 11, 50_000)));
    when(workerRepository.findAll()).thenReturn(List.of(missionWorker, fteWorker));
    when(contractRepository.findAll()).thenReturn(List.of(fteContract));
    when(bankAccountRepository.findAll()).thenReturn(List.of());
    when(missionExecutionRepository.missionExecutionsByDateBetweenAllWorkers(yearStart, yearEnd))
        .thenReturn(List.of());
    when(invoiceService.extractInvoiceData(any(), any(), any(), any()))
        .thenAnswer(
            invocation -> {
              InvoiceForm passedForm = invocation.getArgument(0);
              List<Contract> passedContracts = invocation.getArgument(1);
              var total =
                  passedContracts.isEmpty()
                      ? BigDecimal.valueOf(2000)
                      : BigDecimal.valueOf(FTE_MONTHLY_PAY);
              return new InvoiceForm(
                  passedForm.id(),
                  passedForm.yearMonth(),
                  LocalDate.now(),
                  LocalDate.now().plusDays(3),
                  "job",
                  0.0d,
                  BigDecimal.valueOf(1000),
                  BigDecimal.valueOf(1000), // first line only: must not be what is summed
                  false,
                  null,
                  null,
                  null,
                  null,
                  total,
                  "Zéro",
                  "Banque: Multi");
            });

    var financialPlan = subject.financialPlan(testYear);

    assertNotNull(financialPlan);
    assertEquals(
        "550000.0", financialPlan.plannedCost().get(YearMonth.of(testYear, 1)).ppMontant().trim());
    assertEquals(
        "0.0", financialPlan.plannedCost().get(YearMonth.of(testYear, 2)).ppMontant().trim());
    assertEquals(
        "302000.0", financialPlan.executedCost().get(YearMonth.of(testYear, 1)).ppMontant().trim());
    assertEquals(
        "302000.0",
        financialPlan.executedCost().get(YearMonth.of(testYear, 12)).ppMontant().trim());
    assertEquals(12, financialPlan.executedCost().size());
    assertTrue(financialPlan.koContracts().isEmpty());

    verify(contractRepository).findByYearBetween(testYear, testYear + 1);
    verify(workerRepository).findAll();
    verify(missionExecutionRepository).missionExecutionsByDateBetweenAllWorkers(yearStart, yearEnd);
    verify(invoiceService, org.mockito.Mockito.times(24))
        .extractInvoiceData(any(), any(), any(), any());
  }

  @Test
  void executed_cost_only_passes_contracts_covering_the_month() {
    int testYear = 2026;
    var yearStart = LocalDate.of(testYear, 1, 1);
    var yearEnd = LocalDate.of(testYear, 12, 31);
    var endedWorker =
        new Worker("W-201", "Ended", "e@x", "Ended", "a", "c", "nif", "stat", null, null);
    var lateWorker =
        new Worker("W-202", "Late", "l@x", "Late", "a", "c", "nif", "stat", null, null);
    var fteLevel = new ContractLevel("level", fullTimeEmployee, FTE_MONTHLY_PAY, null, null);
    var endedContract =
        new Contract(
            endedWorker,
            "jobTitle",
            fteLevel,
            LocalDate.of(2021, 11, 1).atStartOfDay(ZoneId.systemDefault()).toInstant(),
            LocalDate.of(2025, 12, 31).atStartOfDay(ZoneId.systemDefault()).toInstant(),
            null,
            "company",
            "contractBucketKey");
    var lateContract =
        new Contract(
            lateWorker,
            "jobTitle",
            fteLevel,
            LocalDate.of(2026, 6, 15).atStartOfDay(ZoneId.systemDefault()).toInstant(),
            null,
            null,
            "company",
            "contractBucketKey");

    when(contractRepository.findByYearBetween(testYear, testYear + 1)).thenReturn(List.of());
    when(workerRepository.findAll()).thenReturn(List.of(endedWorker, lateWorker));
    when(contractRepository.findAll()).thenReturn(List.of(endedContract, lateContract));
    when(bankAccountRepository.findAll()).thenReturn(List.of());
    when(missionExecutionRepository.missionExecutionsByDateBetweenAllWorkers(yearStart, yearEnd))
        .thenReturn(List.of());
    when(invoiceService.extractInvoiceData(any(), any(), any(), any()))
        .thenAnswer(
            invocation -> {
              List<Contract> passedContracts = invocation.getArgument(1);
              assertTrue(passedContracts.stream().noneMatch(c -> c.equals(endedContract)));
              InvoiceForm passedForm = invocation.getArgument(0);
              var total = passedContracts.isEmpty() ? null : BigDecimal.valueOf(FTE_MONTHLY_PAY);
              return new InvoiceForm(
                  passedForm.id(),
                  passedForm.yearMonth(),
                  null,
                  null,
                  null,
                  null,
                  null,
                  null,
                  false,
                  null,
                  null,
                  null,
                  null,
                  total,
                  null,
                  null);
            });

    var executedCost = subject.financialPlan(testYear).executedCost();

    assertEquals("0.0", executedCost.get(YearMonth.of(testYear, 1)).ppMontant().trim());
    assertEquals("0.0", executedCost.get(YearMonth.of(testYear, 5)).ppMontant().trim());
    assertEquals("300000.0", executedCost.get(YearMonth.of(testYear, 6)).ppMontant().trim());
    assertEquals("300000.0", executedCost.get(YearMonth.of(testYear, 12)).ppMontant().trim());
  }

  @Test
  void company_filter_keeps_only_that_company_contracts_and_the_work_done_under_them() {
    int testYear = 2026;
    var yearStart = LocalDate.of(testYear, 1, 1);
    var yearEnd = LocalDate.of(testYear, 12, 31);
    var switcher =
        new Worker("W-301", "Switcher", "s@x", "Switcher", "a", "c", "nif", "stat", null, null);
    var numerOnly =
        new Worker("W-302", "Numer only", "n@x", "Numer only", "a", "c", "nif", "stat", null, null);
    var level = new ContractLevel("level", studentContractor, null, 50_000d, null);
    var switcherNumer =
        contract(switcher, level, LocalDate.of(2026, 1, 1), LocalDate.of(2026, 6, 14), "Numer");
    var switcherHei = contract(switcher, level, LocalDate.of(2026, 6, 15), null, "HEI");
    var numerOnlyNumer = contract(numerOnly, level, LocalDate.of(2026, 1, 1), null, "Numer");
    // distinct workers: planned cost aggregates per worker (code - name), so shared/blank
    // identities would collide and drop a contract
    var plannedHeiWorker =
        new Worker(
            "W-303", "Planned HEI", "ph@x", "Planned HEI", "a", "c", "nif", "stat", null, null);
    var plannedNumerWorker =
        new Worker(
            "W-304", "Planned Numer", "pn@x", "Planned Numer", "a", "c", "nif", "stat", null, null);
    var plannedHei =
        new Contract(
            plannedHeiWorker,
            "jobTitle",
            level,
            JAN1_2026.atStartOfDay(ZoneId.systemDefault()).toInstant(),
            null,
            Duration.ofDays(11),
            "HEI",
            "contractBucketKey");
    var plannedNumer =
        new Contract(
            plannedNumerWorker,
            "jobTitle",
            level,
            JAN1_2026.atStartOfDay(ZoneId.systemDefault()).toInstant(),
            null,
            Duration.ofDays(2),
            "Numer",
            "contractBucketKey");

    when(contractRepository.findByYearBetween(testYear, testYear + 1)).thenReturn(List.of(plannedHei, plannedNumer));
    when(workerRepository.findAll()).thenReturn(List.of(switcher, numerOnly));
    when(contractRepository.findAll())
        .thenReturn(List.of(switcherNumer, switcherHei, numerOnlyNumer));
    when(bankAccountRepository.findAll()).thenReturn(List.of());
    when(missionExecutionRepository.missionExecutionsByDateBetweenAllWorkers(yearStart, yearEnd))
        .thenReturn(
            List.of(
                execution(switcher, LocalDate.of(2026, 6, 10)),
                execution(switcher, LocalDate.of(2026, 6, 20)),
                execution(numerOnly, LocalDate.of(2026, 6, 5))));
    // 1000 per execution received, so that the test sees which executions each company pays for
    when(invoiceService.extractInvoiceData(any(), any(), any(), any()))
        .thenAnswer(
            invocation -> {
              InvoiceForm passedForm = invocation.getArgument(0);
              List<MissionExecution> passedExecutions = invocation.getArgument(2);
              var total = BigDecimal.valueOf(1000L * passedExecutions.size());
              return new InvoiceForm(
                  passedForm.id(),
                  passedForm.yearMonth(),
                  null,
                  null,
                  null,
                  null,
                  null,
                  null,
                  false,
                  null,
                  null,
                  null,
                  null,
                  total,
                  null,
                  null);
            });

    var all = subject.financialPlan(testYear, null);
    var hei = subject.financialPlan(testYear, "HEI");
    var numer = subject.financialPlan(testYear, "Numer");

    assertEquals("650000.0", all.plannedCost().get(YearMonth.of(testYear, 1)).ppMontant().trim());
    assertEquals("550000.0", hei.plannedCost().get(YearMonth.of(testYear, 1)).ppMontant().trim());
    assertEquals("100000.0", numer.plannedCost().get(YearMonth.of(testYear, 1)).ppMontant().trim());

    assertEquals("3000.0", all.executedCost().get(YearMonth.of(testYear, 6)).ppMontant().trim());
    assertEquals("1000.0", hei.executedCost().get(YearMonth.of(testYear, 6)).ppMontant().trim());
    assertEquals("2000.0", numer.executedCost().get(YearMonth.of(testYear, 6)).ppMontant().trim());
    assertEquals("0.0", hei.executedCost().get(YearMonth.of(testYear, 1)).ppMontant().trim());
  }

  @Test
  void companies_are_the_distinct_signing_companies_sorted() {
    var worker = new Worker("W-401", "W", "w@x", "W", "a", "c", "nif", "stat", null, null);
    var level = new ContractLevel("level", studentContractor, null, 50_000d, null);
    when(contractRepository.findAll())
        .thenReturn(
            List.of(
                contract(worker, level, JAN1_2026, null, "Numer"),
                contract(worker, level, JAN1_2026, null, null),
                contract(worker, level, JAN1_2026, null, "HEI"),
                contract(worker, level, JAN1_2026, null, "Numer")));

    assertEquals(List.of("HEI", "Numer"), subject.companies());
  }

  private static Contract contract(
      Worker worker, ContractLevel level, LocalDate start, LocalDate end, String company) {
    return new Contract(
        worker,
        "jobTitle",
        level,
        start.atStartOfDay(ZoneId.systemDefault()).toInstant(),
        end == null ? null : end.atStartOfDay(ZoneId.systemDefault()).toInstant(),
        null,
        company,
        "contractBucketKey");
  }

  private static MissionExecution execution(Worker worker, LocalDate date) {
    return new MissionExecution(mock(Mission.class), worker, date, 1.0, null, null);
  }

  @Test
  void product_filter_prorates_executed_cost_by_declared_days_on_the_product() {
    int testYear = 2026;
    var yearStart = LocalDate.of(testYear, 1, 1);
    var yearEnd = LocalDate.of(testYear, 12, 31);
    var worker = new Worker("W-501", "W", "w@x", "W", "a", "c", "nif", "stat", null, null);
    var productJc = new Product("JC", "JCloudify", "desc");
    var productAa = new Product("AA", "Andria & Andria", "desc");
    var missionJc = new Mission("M-JC", "t", "d", 10, productJc);
    var missionAa = new Mission("M-AA", "t", "d", 10, productAa);

    when(contractRepository.findByYearBetween(testYear, testYear + 1)).thenReturn(List.of());
    when(contractRepository.findAll()).thenReturn(List.of());
    when(workerRepository.findAll()).thenReturn(List.of(worker));
    when(bankAccountRepository.findAll()).thenReturn(List.of());
    when(missionService.isUnpaidCare(any())).thenReturn(false);
    // June: 2 days on JC, 1 day on AA -> JC share 2/3, AA share 1/3
    when(missionExecutionRepository.missionExecutionsByDateBetweenAllWorkers(yearStart, yearEnd))
        .thenReturn(
            List.of(
                new MissionExecution(missionJc, worker, LocalDate.of(2026, 6, 10), 1.0, null, null),
                new MissionExecution(missionJc, worker, LocalDate.of(2026, 6, 11), 1.0, null, null),
                new MissionExecution(
                    missionAa, worker, LocalDate.of(2026, 6, 12), 1.0, null, null)));
    // every worker-month is paid 300_000 regardless of executions (as an FTE salary would be)
    when(invoiceService.extractInvoiceData(any(), any(), any(), any()))
        .thenAnswer(
            invocation -> {
              InvoiceForm passedForm = invocation.getArgument(0);
              return new InvoiceForm(
                  passedForm.id(),
                  passedForm.yearMonth(),
                  null,
                  null,
                  null,
                  null,
                  null,
                  null,
                  false,
                  null,
                  null,
                  null,
                  null,
                  BigDecimal.valueOf(300_000),
                  null,
                  null);
            });

    var all = subject.financialPlan(testYear, null, null);
    var jc = subject.financialPlan(testYear, null, "JC");
    var aa = subject.financialPlan(testYear, null, "AA");

    assertEquals("300000.0", all.executedCost().get(YearMonth.of(testYear, 6)).ppMontant().trim());
    assertEquals("200000.0", jc.executedCost().get(YearMonth.of(testYear, 6)).ppMontant().trim());
    assertEquals("100000.0", aa.executedCost().get(YearMonth.of(testYear, 6)).ppMontant().trim());
    // no declared days in January -> nothing attributable to any product
    assertEquals("0.0", jc.executedCost().get(YearMonth.of(testYear, 1)).ppMontant().trim());
  }
}
