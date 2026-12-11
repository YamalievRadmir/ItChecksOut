package ru.sklad.app.views;
import org.junit.jupiter.api.Test;
import com.vaadin.flow.component.*;
import com.vaadin.flow.component.button.Button;
import com.vaadin.flow.component.combobox.ComboBox;
import ru.sklad.app.entity.Product;
import ru.sklad.app.entity.Sale;
import ru.sklad.app.repository.ProductRepository;
import ru.sklad.app.service.*;
import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Stream;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
class SessionCartTest {
    Stream<Component> tree(Component c) { return Stream.concat(Stream.of(c),c.getChildren().flatMap(this::tree)); }
    Button button(SalesView view,String text) { return tree(view).filter(Button.class::isInstance).map(Button.class::cast).filter(b -> text.equals(b.getText())).findFirst().orElseThrow(); }
    SalesView view(SessionCart cart,ProductRepository products,SalesService sales) {
        return new SalesView(products,sales,mock(PermissionService.class),mock(HeldCartService.class),mock(PurchaseOrderService.class),mock(ProductAlternativeService.class),cart);
    }
    Product product() { Product p=new Product(); p.setId(1L); p.setName("Корм"); p.setStockQuantity(BigDecimal.TEN); p.setRetailPrice(BigDecimal.TEN); return p; }
    @Test void navigationPreservesCartAndSearchCloses() throws Exception {
        UI.setCurrent(new UI());
        try {
            SessionCart session=new SessionCart(); var products=mock(ProductRepository.class); var sales=mock(SalesService.class);
            when(products.reservedForDelivery(anyLong(),any(),any())).thenReturn(BigDecimal.ZERO); Product p=product(); when(products.findById(1L)).thenReturn(Optional.of(p));
            SalesView first=view(session,products,sales);
            var field=SalesView.class.getDeclaredField("matches"); field.setAccessible(true); ComboBox<?> matches=(ComboBox<?>)field.get(first); matches.setOpened(true);
            var add=SalesView.class.getDeclaredMethod("addProduct",Product.class); add.setAccessible(true); add.invoke(first,p);
            assertFalse(matches.isOpened()); assertEquals(BigDecimal.ONE,session.getItems().get(1L).quantity);
            SalesView second=view(session,products,sales);
            assertEquals(1,session.getItems().size()); assertEquals(BigDecimal.ONE,session.getItems().get(1L).quantity);
            assertTrue(new SessionCart().getItems().isEmpty());
            button(second,"Очистить").click(); assertTrue(session.getItems().isEmpty());
        } finally { UI.setCurrent(null); }
    }
    @Test void wholesaleModePricesEveryCartItemAndShowsPackageWeight() throws Exception {
        UI.setCurrent(new UI());
        try {
            SessionCart session = new SessionCart(); Product p = product(); p.setWholesalePrice(new BigDecimal("8.50")); p.setPackageWeightKg(new BigDecimal("25"));
            session.getItems().put(1L, new SessionCart.CartItem(p));
            var view = view(session, mock(ProductRepository.class), mock(SalesService.class));
            var toggle = (com.vaadin.flow.component.checkbox.Checkbox) field(view, "wholesaleMode"); toggle.setValue(true);
            assertEquals(new BigDecimal("8.50"), session.getItems().get(1L).price);
            assertTrue(((com.vaadin.flow.component.html.Span) field(view, "totalWeight")).getText().contains("25 кг"));
            assertTrue(session.isWholesale());
            SessionCart.CartItem line = session.getItems().get(1L);
            assertEquals("8.50 ₽", SalesView.formatCartPrice(line.price, true));
            assertEquals(new BigDecimal("8.50"), line.sum());
            var draft = ru.sklad.app.util.DraftReceipts.sale(List.of(new ru.sklad.app.util.DraftReceipts.Line("Корм", "мешок", line.quantity, line.price, p.getPackageWeightKg())));
            assertEquals(new BigDecimal("8.50"), draft.getItems().get(0).getRetailPrice());
            assertEquals(new BigDecimal("8.50"), draft.getItems().get(0).getTotalSum());
            session.settings(10, "%", true, "Наличные");
            var discount = ru.sklad.app.util.DiscountCalculator.discount(line.sum(), BigDecimal.TEN, "%");
            assertEquals(new BigDecimal("0.85"), discount);
            assertEquals(new BigDecimal("7.65"), line.sum().subtract(discount));
            toggle.setValue(false);
            assertEquals(BigDecimal.TEN, session.getItems().get(1L).price);
        } finally { UI.setCurrent(null); }
    }
    @Test void individualWholesalePricesRecalculateEveryLineDiscountAndReceipt() throws Exception {
        UI.setCurrent(new UI());
        try {
            SessionCart session = new SessionCart();
            Product first = product(); first.setName("First"); first.setWholesalePrice(new BigDecimal("8"));
            Product second = product(); second.setId(2L); second.setName("Second"); second.setRetailPrice(new BigDecimal("20")); second.setWholesalePrice(new BigDecimal("15"));
            SessionCart.CartItem firstLine = new SessionCart.CartItem(first); firstLine.quantity = new BigDecimal("2");
            SessionCart.CartItem secondLine = new SessionCart.CartItem(second); secondLine.quantity = new BigDecimal("3");
            session.getItems().put(1L, firstLine); session.getItems().put(2L, secondLine);
            session.settings(10, "%", true, "Наличные");
            PermissionService permissions = mock(PermissionService.class); when(permissions.hasPermission("canGiveDiscount")).thenReturn(true);
            SalesView view = new SalesView(mock(ProductRepository.class), mock(SalesService.class), permissions,
                    mock(HeldCartService.class), mock(PurchaseOrderService.class), mock(ProductAlternativeService.class), session);
            assertNotNull(((com.vaadin.flow.component.grid.Grid<?>) field(view, "grid")).getColumnByKey("wholesale"));
            assertEquals("Сумма без скидки: 80.00 ₽", ((com.vaadin.flow.component.html.Span) field(view, "subtotalText")).getText());
            assertEquals("К оплате: 72.00 ₽", ((com.vaadin.flow.component.html.Span) field(view, "total")).getText());
            var chooseWholesale = SalesView.class.getDeclaredMethod("setLineWholesale", SessionCart.CartItem.class, boolean.class);
            chooseWholesale.setAccessible(true);
            chooseWholesale.invoke(view, firstLine, true);
            assertEquals(new BigDecimal("76.00"), new BigDecimal(((com.vaadin.flow.component.html.Span) field(view, "subtotalText")).getText().replace("Сумма без скидки: ", "").replace(" ₽", "")));
            assertEquals("К оплате: 68.40 ₽", ((com.vaadin.flow.component.html.Span) field(view, "total")).getText());
            var displayLinePrice = SalesView.class.getDeclaredMethod("displayLinePrice", SessionCart.CartItem.class);
            displayLinePrice.setAccessible(true);
            assertTrue(((String) displayLinePrice.invoke(view, firstLine)).contains("Опт.: 8.00 ₽"));
            assertTrue(((String) displayLinePrice.invoke(view, secondLine)).contains("Обычная: 20.00 ₽"));
            chooseWholesale.invoke(view, secondLine, true);
            assertEquals("Сумма без скидки: 61.00 ₽", ((com.vaadin.flow.component.html.Span) field(view, "subtotalText")).getText());
            assertEquals("К оплате: 54.90 ₽", ((com.vaadin.flow.component.html.Span) field(view, "total")).getText());
            secondLine.quantity = new BigDecimal("4");
            var updateTotal = SalesView.class.getDeclaredMethod("updateTotal"); updateTotal.setAccessible(true); updateTotal.invoke(view);
            assertEquals("Сумма без скидки: 76.00 ₽", ((com.vaadin.flow.component.html.Span) field(view, "subtotalText")).getText());
            secondLine.quantity = new BigDecimal("3"); updateTotal.invoke(view);
            var printLines = SalesView.class.getDeclaredMethod("printLines"); printLines.setAccessible(true);
            @SuppressWarnings("unchecked") var lines = (List<ru.sklad.app.util.DraftReceipts.Line>) printLines.invoke(view);
            assertEquals(new BigDecimal("8"), lines.get(0).price()); assertEquals(new BigDecimal("15"), lines.get(1).price());
            var receipt = ru.sklad.app.util.DraftReceipts.sale(lines);
            assertEquals(new BigDecimal("61.00"), receipt.getTotalSum());
            assertEquals(new BigDecimal("16.00"), receipt.getItems().get(0).getTotalSum());
            assertEquals(new BigDecimal("45.00"), receipt.getItems().get(1).getTotalSum());
            chooseWholesale.invoke(view, secondLine, false);
            var wholeCart = (com.vaadin.flow.component.checkbox.Checkbox) field(view, "wholesaleMode"); wholeCart.setValue(true);
            assertEquals("Сумма без скидки: 61.00 ₽", ((com.vaadin.flow.component.html.Span) field(view, "subtotalText")).getText());
            assertTrue(session.isWholesale());
        } finally { UI.setCurrent(null); }
    }
    @Test void wholesaleMissingPriceShowsNoZeroAndBlocksPaymentAndReceipt() throws Exception {
        UI.setCurrent(new UI());
        try (var notifications = mockStatic(com.vaadin.flow.component.notification.Notification.class)) {
            SessionCart session = new SessionCart(); Product p = product(); p.setWholesalePrice(null);
            session.getItems().put(1L, new SessionCart.CartItem(p)); session.wholesale(true);
            var view = view(session, mock(ProductRepository.class), mock(SalesService.class));
            var total = (com.vaadin.flow.component.html.Span) field(view, "total");
            var status = (com.vaadin.flow.component.html.Span) field(view, "discountText");
            assertEquals("К оплате: —", total.getText()); assertTrue(status.getText().contains("Корм"));
            assertEquals("Оптовая цена не задана", SalesView.formatCartPrice(null, true));
            assertFalse(button(view, "Оплатить").isEnabled());
            var lines = SalesView.class.getDeclaredMethod("printLines"); lines.setAccessible(true);
            assertThrows(java.lang.reflect.InvocationTargetException.class, () -> lines.invoke(view));
        } finally { UI.setCurrent(null); }
    }
    @Test void missingIndividualWholesalePriceNamesProductAndBlocksCheckoutAndDocuments() throws Exception {
        UI.setCurrent(new UI());
        try (var notifications = mockStatic(com.vaadin.flow.component.notification.Notification.class)) {
            SessionCart session = new SessionCart(); Product p = product(); p.setWholesalePrice(null);
            SessionCart.CartItem line = new SessionCart.CartItem(p); session.getItems().put(1L, line);
            SalesView view = view(session, mock(ProductRepository.class), mock(SalesService.class));
            var select = SalesView.class.getDeclaredMethod("setLineWholesale", SessionCart.CartItem.class, boolean.class); select.setAccessible(true);
            select.invoke(view, line, true);
            assertEquals("К оплате: —", ((com.vaadin.flow.component.html.Span) field(view, "total")).getText());
            assertEquals("Сумма без скидки: —", ((com.vaadin.flow.component.html.Span) field(view, "subtotalText")).getText());
            assertTrue(((com.vaadin.flow.component.html.Span) field(view, "discountText")).getText().contains("Корм"));
            assertFalse(button(view, "Оплатить").isEnabled());
            assertFalse(((Button) field(view, "printReceipt")).isEnabled());
            assertFalse(((com.vaadin.flow.component.orderedlayout.HorizontalLayout) field(view, "receipt")).isEnabled());
            var lines = SalesView.class.getDeclaredMethod("printLines"); lines.setAccessible(true);
            assertThrows(java.lang.reflect.InvocationTargetException.class, () -> lines.invoke(view));
        } finally { UI.setCurrent(null); }
    }
    @Test void productLabelsKeepNameAndAppendPackageWeightOnlyWhenSet() throws Exception {
        Product old = product(); assertNull(old.getPackageWeightKg()); assertNull(old.getExpirationDate());
        var view = view(new SessionCart(), mock(ProductRepository.class), mock(SalesService.class));
        var label = SalesView.class.getDeclaredMethod("productLabel", Product.class); label.setAccessible(true);
        assertEquals("Корм", label.invoke(view, old));

        Product grain = product(); grain.setName("Зерно"); grain.setPackageWeightKg(new BigDecimal("30.00")); grain.setUnit("кг");
        assertEquals("Зерно — 30 кг", label.invoke(view, grain));
        assertEquals("Зерно — 30 кг", ru.sklad.app.util.ProductDisplayLabel.of(grain));
        assertFalse(ru.sklad.app.util.ProductDisplayLabel.of(grain).contains("кг кг"));
        assertTrue(ProductSuggestionsDialog.stockLabel(grain).startsWith("Зерно — 30 кг (Остаток:"));
        var searchLabel = SalesView.class.getDeclaredMethod("searchProductLabel", Product.class); searchLabel.setAccessible(true);
        assertTrue(((String) searchLabel.invoke(view, grain)).startsWith("Зерно — 30 кг (Остаток:"));
    }
    @Test void paymentFailureKeepsCartAndSuccessClearsIt() {
        UI.setCurrent(new UI());
        try {
            SessionCart session=new SessionCart(); var products=mock(ProductRepository.class); var sales=mock(SalesService.class);
            when(products.reservedForDelivery(anyLong(),any(),any())).thenReturn(BigDecimal.ZERO); Product p=product(); when(products.findById(1L)).thenReturn(Optional.of(p)); session.getItems().put(1L,new SessionCart.CartItem(p));
            when(sales.conductSale(anyMap(),anyMap(),any(),anyString(),anyString(),anyMap(),anyBoolean())).thenThrow(new IllegalArgumentException("Цена изменилась")).thenReturn(new Sale());
            var view=view(session,products,sales); button(view,"Оплатить").click(); assertEquals(1,session.getItems().size());
            button(view,"Оплатить").click(); assertTrue(session.getItems().isEmpty());
        } finally { UI.setCurrent(null); }
    }
    Object field(SalesView view, String name) throws Exception {
        var field=SalesView.class.getDeclaredField(name);field.setAccessible(true);return field.get(view);
    }
    @Test void holdingClearsCartGridDiscountAndTotalsOnlyAfterSuccess() throws Exception {
        UI.setCurrent(new UI());
        try (var notifications = mockStatic(com.vaadin.flow.component.notification.Notification.class)) {
            SessionCart session=new SessionCart();var products=mock(ProductRepository.class);var held=mock(HeldCartService.class);
            var permissions=mock(PermissionService.class);when(permissions.hasPermission("canGiveDiscount")).thenReturn(true);
            session.getItems().put(1L,new SessionCart.CartItem(product()));session.settings(20,"%",true,"Безнал");
            when(held.count()).thenReturn(0L,1L);
            var view=new SalesView(products,mock(SalesService.class),permissions,held,mock(PurchaseOrderService.class),mock(ProductAlternativeService.class),session);
            button(view,"Отложить чек").click();
            verify(held).hold(eq(Map.of(1L,BigDecimal.ONE)),eq(Map.of(1L,false)),eq(false),eq(BigDecimal.valueOf(20.0)),eq("%"),eq("Безнал"));
            assertTrue(session.getItems().isEmpty());assertFalse(session.isDiscountApplied());assertEquals(0,session.getDiscountValue());assertEquals("%",session.getDiscountType());
            assertEquals("Наличные",session.getPaymentMethod());
            var grid=(com.vaadin.flow.component.grid.Grid<?>)field(view,"grid");assertEquals(0,grid.getListDataView().getItemCount());
            assertTrue(((com.vaadin.flow.component.html.Span)field(view,"subtotalText")).getText().endsWith("0.00 ₽"));
            assertTrue(((com.vaadin.flow.component.html.Span)field(view,"total")).getText().endsWith("0.00 ₽"));
            assertEquals("Отложенные чеки (1)",((Button)field(view,"heldCartsButton")).getText());
            assertFalse(((com.vaadin.flow.component.checkbox.Checkbox)field(view,"applyDiscount")).getValue());
        } finally { UI.setCurrent(null); }
    }
    @Test void failedHoldKeepsCartAndClearResetsIt() throws Exception {
        UI.setCurrent(new UI());
        try (var notifications = mockStatic(com.vaadin.flow.component.notification.Notification.class)) {
            SessionCart session=new SessionCart();var held=mock(HeldCartService.class);var permissions=mock(PermissionService.class);
            when(permissions.hasPermission("canGiveDiscount")).thenReturn(true);
            session.getItems().put(1L,new SessionCart.CartItem(product()));session.settings(20,"%",true,"Безнал");
            doThrow(new IllegalArgumentException("Не удалось отложить")).when(held).hold(anyMap(),anyMap(),anyBoolean(),any(),anyString(),anyString());
            var view=new SalesView(mock(ProductRepository.class),mock(SalesService.class),permissions,held,mock(PurchaseOrderService.class),mock(ProductAlternativeService.class),session);
            button(view,"Отложить чек").click();assertEquals(1,session.getItems().size());assertTrue(session.isDiscountApplied());assertEquals(20,session.getDiscountValue());
            button(view,"Очистить").click();assertTrue(session.getItems().isEmpty());assertFalse(session.isDiscountApplied());assertEquals(0,session.getDiscountValue());
            assertEquals(0,((com.vaadin.flow.component.grid.Grid<?>)field(view,"grid")).getListDataView().getItemCount());
        } finally { UI.setCurrent(null); }
    }
}
