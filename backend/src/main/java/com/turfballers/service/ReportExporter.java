package com.turfballers.service;

import com.lowagie.text.*;
import com.lowagie.text.Font;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;
import com.turfballers.dto.Responses.Report;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/** The same tables feed both formats. */
@Component
public class ReportExporter {
    private record Sheet(String title, List<String> header, List<List<Object>> rows) {}

    private List<Sheet> sheets(Report r) {
        List<List<Object>> summary = new ArrayList<>();
        summary.add(List.of("Bookings", r.bookings()));
        summary.add(List.of("Booking value (INR)", r.bookingValue()));
        summary.add(List.of("Amount collected (INR)", r.amountCollected()));
        summary.add(List.of("Pending payments (INR)", r.pendingPayments()));
        summary.add(List.of("Expenses (INR)", r.expenses()));
        summary.add(List.of("Net income (INR)", r.netIncome()));
        summary.add(List.of("Attendance present", r.present()));
        summary.add(List.of("Attendance absent", r.absent()));
        summary.add(List.of("Cancellations", r.cancellations()));

        return List.of(
                new Sheet("Summary", List.of("Measure", "Value"), summary),
                new Sheet("Bookings", List.of("Reference", "Customer", "Date", "Time", "Amount", "Paid", "Balance", "Status"),
                        r.bookingList().stream().map(b -> List.<Object>of(b.reference(), b.memberName(), b.date().toString(),
                                b.startTime() + "-" + b.endTime(), b.amount(), b.paid(), b.balance(), b.status().name())).toList()),
                new Sheet("Payments", List.of("Date", "Booking", "Customer", "Type", "Method", "Amount"),
                        r.paymentList().stream().map(p -> List.<Object>of(p.paidOn().toString(), p.bookingReference(),
                                p.memberName(), p.type().name(), p.method().name(), p.amount())).toList()),
                new Sheet("Expenses", List.of("Date", "Description", "Category", "Method", "Amount"),
                        r.expenseList().stream().map(e -> List.<Object>of(e.date().toString(), e.description(),
                                e.category().name(), e.paymentMethod().name(), e.amount())).toList()));
    }

    public byte[] excel(Report report) {
        try (Workbook book = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            CellStyle bold = book.createCellStyle();
            var font = book.createFont();
            font.setBold(true);
            bold.setFont(font);
            CellStyle money = book.createCellStyle();
            money.setDataFormat(book.createDataFormat().getFormat("#,##0.00"));
            for (Sheet sheet : sheets(report)) {
                var page = book.createSheet(sheet.title());
                var head = page.createRow(0);
                for (int c = 0; c < sheet.header().size(); c++) {
                    var cell = head.createCell(c);
                    cell.setCellValue(sheet.header().get(c));
                    cell.setCellStyle(bold);
                    page.setColumnWidth(c, 22 * 256);
                }
                int index = 1;
                for (List<Object> values : sheet.rows()) {
                    var row = page.createRow(index++);
                    for (int c = 0; c < values.size(); c++) {
                        var cell = row.createCell(c);
                        Object v = values.get(c);
                        // Text is stored as a string cell, never a formula
                        if (v instanceof BigDecimal n) {
                            cell.setCellValue(n.doubleValue());
                            cell.setCellStyle(money);
                        } else if (v instanceof Number n) {
                            cell.setCellValue(n.doubleValue());
                        } else {
                            cell.setCellValue(String.valueOf(v));
                        }
                    }
                }
            }
            book.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Could not build the spreadsheet", ex);
        }
    }

    public byte[] pdf(Report report) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4.rotate(), 36, 36, 36, 36);
        PdfWriter.getInstance(document, out);
        document.open();
        Font title = new Font(Font.HELVETICA, 16, Font.BOLD);
        Font heading = new Font(Font.HELVETICA, 12, Font.BOLD);
        Font text = new Font(Font.HELVETICA, 9);
        Font head = new Font(Font.HELVETICA, 9, Font.BOLD);
        String name = report.period().substring(0, 1).toUpperCase() + report.period().substring(1);
        document.add(new Paragraph("TURF-BALLERS " + name + " Report", title));
        document.add(new Paragraph(report.from() + " to " + report.to(), text));
        for (Sheet sheet : sheets(report)) {
            Paragraph p = new Paragraph(sheet.title(), heading);
            p.setSpacingBefore(14);
            p.setSpacingAfter(6);
            document.add(p);
            if (sheet.rows().isEmpty()) {
                document.add(new Paragraph("None", text));
                continue;
            }
            PdfPTable table = new PdfPTable(sheet.header().size());
            table.setWidthPercentage(100);
            table.setHeaderRows(1);
            for (String h : sheet.header()) {
                PdfPCell cell = new PdfPCell(new Phrase(h, head));
                cell.setBackgroundColor(new Color(209, 250, 229));
                table.addCell(cell);
            }
            sheet.rows().forEach(row -> row.forEach(v -> table.addCell(new Phrase(String.valueOf(v), text))));
            document.add(table);
        }
        document.close();
        return out.toByteArray();
    }
}
