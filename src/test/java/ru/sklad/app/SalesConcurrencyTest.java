package ru.sklad.app;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import ru.sklad.app.repository.*;
import ru.sklad.app.service.*;
import ru.sklad.app.entity.Product;
import java.math.BigDecimal;
import java.util.Map;
import java.util.concurrent.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

@DataJpaTest(showSql = false)
@org.junit.jupiter.api.extension.ExtendWith(ru.sklad.app.TestShopContext.class)
@Import({ru.sklad.app.util.SecurityUtils.class, SalesService.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class SalesConcurrencyTest {
    @Autowired ProductRepository products;
    @Autowired SaleRepository sales;
    @Autowired SalesService service;
    @MockitoBean PermissionService permissions;
    @MockitoBean AuditService audit;

    @Test void onlyOneSellerCanBuyLastUnit() throws Exception {
        Product product = new Product();
        product.setName("Last unit"); product.setStockQuantity(BigDecimal.ONE);
        product.setRetailPrice(BigDecimal.TEN);
        Long id = products.saveAndFlush(product).getId();
        long before = sales.count();
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        var shop = ru.sklad.app.util.SecurityUtils.currentShop();
        Callable<Boolean> pay = () -> ru.sklad.app.util.SecurityUtils.inShop(shop, () -> {
            ready.countDown(); try { start.await(); } catch (InterruptedException ex) { throw new RuntimeException(ex); }
            try { service.conductSale(Map.of(id, BigDecimal.ONE), Map.of(id, BigDecimal.TEN)); return true; }
            catch (InsufficientStockException expected) { return false; }
        });
        var pool = Executors.newFixedThreadPool(2);
        try {
            var first = pool.submit(pay); var second = pool.submit(pay);
            assertTrue(ready.await(10, TimeUnit.SECONDS)); start.countDown();
            assertNotEquals(first.get(20, TimeUnit.SECONDS), second.get(20, TimeUnit.SECONDS));
            assertEquals(0, products.findById(id).orElseThrow().getStockQuantity().signum());
            assertEquals(before + 1, sales.count());
        } finally { start.countDown(); pool.shutdownNow(); }
    }

    @Test void staleProductCannotRestoreSoldStock() {
        Product product = new Product(); product.setName("Stale editor");
        product.setStockQuantity(BigDecimal.ONE); product.setRetailPrice(BigDecimal.TEN);
        product = products.saveAndFlush(product);
        Product stale = products.findById(product.getId()).orElseThrow();
        service.conductSale(Map.of(product.getId(), BigDecimal.ONE), Map.of(product.getId(), BigDecimal.TEN));
        assertThrows(org.springframework.dao.OptimisticLockingFailureException.class, () -> products.saveAndFlush(stale));
    }

    @Test void mixedWholesaleFlagsUseServerPricesAndRecomputeDiscountedSaleTotal() {
        when(permissions.hasPermission("canGiveDiscount")).thenReturn(true);
        Product first = new Product(); first.setName("First mixed"); first.setStockQuantity(new BigDecimal("5"));
        first.setRetailPrice(new BigDecimal("10")); first.setWholesalePrice(new BigDecimal("8"));
        first = products.saveAndFlush(first);
        Product second = new Product(); second.setName("Second mixed"); second.setStockQuantity(new BigDecimal("5"));
        second.setRetailPrice(new BigDecimal("20")); second.setWholesalePrice(new BigDecimal("15"));
        second = products.saveAndFlush(second);
        Long firstId = first.getId(), secondId = second.getId();
        var quantities = Map.of(firstId, new BigDecimal("2"), secondId, new BigDecimal("3"));
        var selections = Map.of(firstId, true, secondId, false);
        var chosenPrices = Map.of(firstId, new BigDecimal("8"), secondId, new BigDecimal("20"));

        assertThrows(IllegalArgumentException.class, () -> service.conductSale(quantities,
                Map.of(firstId, new BigDecimal("10"), secondId, new BigDecimal("20")),
                BigDecimal.TEN, "%", "CASH", selections, false));

        var sale = service.conductSale(quantities, chosenPrices, BigDecimal.TEN, "%", "CASH", selections, false);
        assertEquals(new BigDecimal("76.00"), sale.getTotalSum());
        assertEquals(new BigDecimal("7.60"), sale.getDiscountSum());
        assertEquals(new BigDecimal("68.40"), sale.getFinalSum());
        assertEquals(new BigDecimal("8.00"), sale.getItems().stream().filter(i -> i.getProductName().equals("First mixed")).findFirst().orElseThrow().getRetailPrice());
        assertEquals(new BigDecimal("20.00"), sale.getItems().stream().filter(i -> i.getProductName().equals("Second mixed")).findFirst().orElseThrow().getRetailPrice());

        Product global = new Product(); global.setName("Global mode"); global.setStockQuantity(BigDecimal.ONE);
        global.setRetailPrice(new BigDecimal("7")); global.setWholesalePrice(new BigDecimal("5"));
        global = products.saveAndFlush(global);
        var globalSale = service.conductSale(Map.of(global.getId(), BigDecimal.ONE),
                Map.of(global.getId(), new BigDecimal("5")), BigDecimal.ZERO, "%", "CASH", Map.of(global.getId(), false), true);
        assertEquals(new BigDecimal("5.00"), globalSale.getItems().get(0).getRetailPrice());

        Product noWholesale = new Product(); noWholesale.setName("No wholesale price"); noWholesale.setStockQuantity(BigDecimal.ONE);
        noWholesale.setRetailPrice(new BigDecimal("7"));
        noWholesale = products.saveAndFlush(noWholesale);
        Long noWholesaleId = noWholesale.getId();
        assertThrows(IllegalArgumentException.class, () -> service.conductSale(Map.of(noWholesaleId, BigDecimal.ONE),
                Map.of(noWholesaleId, new BigDecimal("7")), BigDecimal.ZERO, "%", "CASH", Map.of(noWholesaleId, true), false));
        assertEquals(new BigDecimal("1.00"), products.findById(noWholesaleId).orElseThrow().getStockQuantity());
    }
}
