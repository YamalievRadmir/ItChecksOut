package ru.sklad.app.controller;

import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.HtmlUtils;
import ru.sklad.app.entity.Sale;
import ru.sklad.app.entity.SaleItem;
import ru.sklad.app.repository.SaleRepository;
import ru.sklad.app.repository.SaleItemRepository;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Objects;

@RestController
public class PrintController {
    private final SaleRepository sales;
    private final SaleItemRepository items;
    public PrintController(SaleRepository sales, SaleItemRepository items) {
        this.sales = sales; this.items = items;
    }
    @GetMapping(value = "/print-receipt/{saleId}", produces = "text/html;charset=UTF-8")
    @PreAuthorize("@permissionService.canAccess('sales') or @permissionService.canAccess('sales-history')")
    @Transactional(readOnly = true)
    public ResponseEntity<String> receipt(@PathVariable Long saleId) {
        Sale sale = sales.findById(saleId).orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Продажа не найдена"));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .contentType(new MediaType("text", "html", java.nio.charset.StandardCharsets.UTF_8))
                .body(render(sale, items.findBySaleId(saleId)));
    }
    @GetMapping(value = "/print-receipt/draft/{token}", produces = "text/html;charset=UTF-8")
    @PreAuthorize("@permissionService.canAccess('sales')")
    public ResponseEntity<String> draft(@PathVariable String token, jakarta.servlet.http.HttpServletRequest request) {
        var lines = ru.sklad.app.util.DraftReceipts.load(request.getSession(false), token);
        if (lines == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Черновик чека не найден");
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
            .contentType(new MediaType("text", "html", java.nio.charset.StandardCharsets.UTF_8))
            .body(render(lines));
    }
    @GetMapping(value = "/shipment/draft/{token}", produces = "text/html;charset=UTF-8")
    @PreAuthorize("@permissionService.canAccess('sales')")
    public ResponseEntity<String> shipment(@PathVariable String token, jakarta.servlet.http.HttpServletRequest request) {
        var lines = ru.sklad.app.util.DraftReceipts.load(request.getSession(false), token);
        if (lines == null || !ru.sklad.app.util.DraftReceipts.isShipment(request.getSession(false), token)) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Документ отгрузки не найден");
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .contentType(new MediaType("text", "html", java.nio.charset.StandardCharsets.UTF_8))
                .body(renderShipment(lines));
    }
    public static String renderShipment(List<ru.sklad.app.util.DraftReceipts.Line> lines) {
        StringBuilder rows = new StringBuilder(); java.math.BigDecimal total = java.math.BigDecimal.ZERO; boolean unknown = false;
        for (var line : lines) {
            var kg = line.packageWeightKg() == null ? null : line.packageWeightKg().multiply(line.quantity());
            if (kg == null) unknown = true; else total = total.add(kg);
            rows.append("<tr><td contenteditable='true'>").append(escape(line.name())).append("</td><td contenteditable='true'>").append(line.quantity())
                    .append("</td><td contenteditable='true'>").append(line.price()).append("</td><td>").append(kg == null ? "Вес не задан" : kg + " кг").append("</td></tr>");
        }
        String sum = total.stripTrailingZeros().toPlainString() + " кг" + (unknown ? " (часть позиций без заданного веса)" : "");
        return "<!doctype html><html lang='ru'><meta charset='utf-8'><meta name='viewport' content='width=device-width'><title>Документ отгрузки</title>"
                + "<style>body{font:16px Arial;max-width:1000px;margin:2em auto;padding:1em}table{width:100%;border-collapse:collapse}th,td{border:1px solid #888;padding:.5em;text-align:left}[contenteditable=true]{background:#fff8db}@media print{.controls{display:none}[contenteditable=true]{background:white}}</style>"
                + "<div class='controls'><button onclick='print()'>Печать</button><span> Поля с бледным фоном можно изменить до печати.</span></div><h1 contenteditable='true'>Товарный документ отгрузки</h1>"
                + "<p>Дата: <span contenteditable='true'>" + java.time.LocalDate.now() + "</span></p><table><thead><tr><th>Товар</th><th>Количество упаковок</th><th>Цена</th><th>Вес</th></tr></thead><tbody>" + rows
                + "</tbody></table><h3>Итоговый вес: <span contenteditable='true'>" + sum + "</span> (т: " + total.divide(new java.math.BigDecimal("1000"),3,java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString() + ")</h3></html>";
    }
    static String render(List<ru.sklad.app.util.DraftReceipts.Line> lines) {
        Sale draft = ru.sklad.app.util.DraftReceipts.sale(lines);
        return render(draft, draft.getItems());
    }
    private static String escape(String value) { return HtmlUtils.htmlEscape(Objects.toString(value, "")); }
    private static String shortName(String name) {
        String value = Objects.toString(name, "");
        return ru.sklad.app.util.ReceiptNames.shorten(value);
    }
    static String render(Sale sale, List<SaleItem> items) {
        StringBuilder html = new StringBuilder("""
                <!doctype html>
                <html lang="ru"><head><meta charset="UTF-8">
                <meta name="viewport" content="width=device-width, initial-scale=1">
                <title>Лист сборки заказа — Всё сходится!</title>
                <style>
                @page { size: 57mm auto; margin: 0; }
                * { box-sizing: border-box; }
                html, body { width: 57mm; margin: 0; padding: 0; background: white; color: black;
                  font-family: 'Courier New', monospace; font-size: 10px; line-height: 1.4; }
                main { width: 57mm; margin: 0; padding: 0; }
                h1 { margin: 0; font-size: 10px; text-align: center; }
                p { margin: 2px 0; overflow-wrap: anywhere; }
                .center { text-align: center; }
                table { width: 100%; border-collapse: collapse; table-layout: fixed; word-wrap: break-word; font-size: 10px; margin: 4px 0; }
                th, td { padding: 5px 0; vertical-align: top; overflow-wrap: anywhere; text-align: right; }
                th:first-child, td:first-child { text-align: left; padding-right: 2px; }
                th { border-top: 1px dashed black; border-bottom: 1px dashed black;
                  font-size: 10px; white-space: nowrap; overflow-wrap: normal; }
                tr { break-inside: avoid; }
                tbody td:last-child { font-weight: bold; font-size: 10px; overflow-wrap: normal; }
                .quantity-value, .quantity-unit { white-space: nowrap; }
                button { font: inherit; cursor: pointer; }
                @media print { .print-controls { display: none !important; } }
                </style></head><body><main>
                <div class="print-controls"><button type="button" onclick="window.print()">Распечатать чек</button></div>
                <h1>Всё сходится!</h1>
                <p class="center">Лист сборки заказа</p>
                """);
        html.append(sale.getId() == null ? "<p>Лист сборки — Чек (Черновик)" : "<p>Чек № " + sale.getId()).append("</p><p>")
                .append(escape((sale.getSaleDate() == null ? "" : sale.getSaleDate().format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")))))
                .append("</p><table><colgroup><col style='width:46%'><col style='width:30%'><col style='width:24%'></colgroup>")
                .append("<thead><tr><th>Наименование</th><th>Количество упаковок</th><th>Вес</th></tr></thead><tbody>");
        for (SaleItem item : items) {
            html.append("<tr><td>").append(escape(shortName(item.getProductName())))
                    .append("</td><td><span class='quantity-value'>").append(escape(Objects.requireNonNullElse(item.getQuantity(), java.math.BigDecimal.ZERO).stripTrailingZeros().toPlainString().replace('.', ',')))
                    .append("</span>")
                    .append(item.getUnit() == null || item.getUnit().isBlank() ? "" : " <span class='quantity-unit'>" + escape(item.getUnit().trim()) + "</span>")
                    .append("</td><td>").append(item.getPackageWeightKg() == null ? "Вес не задан" : escape(item.getPackageWeightKg().multiply(Objects.requireNonNullElse(item.getQuantity(), java.math.BigDecimal.ZERO)).stripTrailingZeros().toPlainString()) + " кг").append("</td></tr>");
        }
        html.append("</tbody></table>");
        java.math.BigDecimal totalWeight = items.stream().filter(item -> item.getPackageWeightKg() != null)
                .map(item -> item.getPackageWeightKg().multiply(Objects.requireNonNullElse(item.getQuantity(), java.math.BigDecimal.ZERO)))
                .reduce(java.math.BigDecimal.ZERO, java.math.BigDecimal::add);
        html.append("<p>Общий вес: ").append(totalWeight.stripTrailingZeros().toPlainString()).append(" кг (")
                .append(totalWeight.divide(new java.math.BigDecimal("1000"), 3, java.math.RoundingMode.HALF_UP).stripTrailingZeros().toPlainString())
                .append(" т)").append(items.stream().anyMatch(item -> item.getPackageWeightKg() == null) ? " — часть веса не задана" : "").append("</p>");
        html.append("</main>")
                .append("<script>window.addEventListener('load', function () { window.print(); }, {once: true});</script></body></html>");
        return html.toString();
    }
}
