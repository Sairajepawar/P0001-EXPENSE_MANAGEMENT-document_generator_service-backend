package com.sairaj.document.generator.service;

import com.sairaj.document.generator.dto.ExpenseDetails;
import com.sairaj.document.generator.dto.ExpenseXml;
import com.sairaj.document.generator.dto.ExpensesXml;
import com.sairaj.document.generator.dto.ReportGenerationJob;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Locale;

@Service
public class ReportGenerationService {

    private final PDFGeneratorService pdfGeneratorService;
    private final ExcelGeneratorService excelGeneratorService;

    public ReportGenerationService(PDFGeneratorService pdfGeneratorService,
                                   ExcelGeneratorService excelGeneratorService) {
        this.pdfGeneratorService = pdfGeneratorService;
        this.excelGeneratorService = excelGeneratorService;
    }

    public byte[] generate(ReportGenerationJob job) throws Exception {
        List<ExpenseDetails> expenses = job.getExpenses() == null ? List.of() : job.getExpenses();
        String fileType = job.getFileType() == null ? "" : job.getFileType().toLowerCase(Locale.ROOT);
        return switch (fileType) {
            case "pdf" -> pdfGeneratorService.generateExpenseReport(toXml(expenses));
            case "xlsx" -> excelGeneratorService.generateExcel(expenses);
            default -> throw new IllegalArgumentException("Unsupported file type: " + job.getFileType());
        };
    }

    private ExpensesXml toXml(List<ExpenseDetails> expenseDetails) {
        ExpensesXml expensesXml = new ExpensesXml();
        expensesXml.setExpenses(
                expenseDetails.stream()
                        .map(this::toXml)
                        .toList()
        );
        return expensesXml;
    }

    private ExpenseXml toXml(ExpenseDetails expenseDetails) {
        ExpenseXml expenseXml = new ExpenseXml();
        expenseXml.setAmount(expenseDetails.getAmount());
        expenseXml.setCategory(expenseDetails.getCategory());
        expenseXml.setDescription(expenseDetails.getDescription());
        expenseXml.setExpenseDate(expenseDetails.getExpenseDate());
        return expenseXml;
    }
}
