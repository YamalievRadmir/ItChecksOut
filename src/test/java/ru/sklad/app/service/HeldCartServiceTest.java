package ru.sklad.app.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import ru.sklad.app.entity.HeldCart;
import ru.sklad.app.entity.Product;
import ru.sklad.app.repository.HeldCartRepository;
import ru.sklad.app.repository.ProductRepository;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class HeldCartServiceTest {
    @Test void legacyHeldCartJsonDefaultsToRetailAndNonGlobalMode() throws Exception {
        String oldFormat = "{\"items\":[{\"productId\":1,\"quantity\":1}],\"discountValue\":0,\"discountType\":\"%\",\"paymentMethod\":\"Наличные\"}";
        var data = new ObjectMapper().readValue(oldFormat, HeldCartService.CartData.class);
        assertFalse(data.wholesaleForWholeCart());
        assertFalse(data.items().get(0).wholesale());
    }

    @Test void heldCartKeepsPerLineWholesaleSelectionAndUsesThosePricesForTotal() throws Exception {
        HeldCartRepository held = mock(HeldCartRepository.class);
        ProductRepository products = mock(ProductRepository.class);
        ObjectMapper mapper = new ObjectMapper();
        HeldCartService service = new HeldCartService(held, products, mapper, mock(PermissionService.class), mock(AuditService.class));
        Product first = product(1L, "First", "10", "8");
        Product second = product(2L, "Second", "20", "15");
        when(products.findById(1L)).thenReturn(Optional.of(first));
        when(products.findById(2L)).thenReturn(Optional.of(second));
        doAnswer(invocation -> { HeldCart value = invocation.getArgument(0); value.setId(55L); return value; })
                .when(held).saveAndFlush(any(HeldCart.class));

        service.hold(Map.of(1L, new BigDecimal("2"), 2L, new BigDecimal("3")),
                Map.of(1L, true, 2L, false), false, BigDecimal.ZERO, "%", "Наличные");

        var captor = org.mockito.ArgumentCaptor.forClass(HeldCart.class);
        verify(held).saveAndFlush(captor.capture());
        HeldCart saved = captor.getValue();
        assertEquals(new BigDecimal("76.00"), saved.getTotalSum());
        when(held.findLockedById(saved.getId())).thenReturn(Optional.of(saved));
        var restored = service.restore(saved.getId());
        assertFalse(restored.wholesaleForWholeCart());
        assertTrue(restored.items().stream().filter(line -> line.product().getId().equals(1L)).findFirst().orElseThrow().wholesale());
        assertFalse(restored.items().stream().filter(line -> line.product().getId().equals(2L)).findFirst().orElseThrow().wholesale());
    }

    @Test void holdRejectsSelectedWholesaleLineWithoutWholesalePrice() {
        ProductRepository products = mock(ProductRepository.class);
        HeldCartService service = new HeldCartService(mock(HeldCartRepository.class), products,
                new ObjectMapper(), mock(PermissionService.class), mock(AuditService.class));
        Product product = product(1L, "Missing price", "10", null);
        when(products.findById(1L)).thenReturn(Optional.of(product));
        assertThrows(IllegalArgumentException.class, () -> service.hold(Map.of(1L, BigDecimal.ONE),
                Map.of(1L, true), false, BigDecimal.ZERO, "%", "Наличные"));
    }

    private Product product(Long id, String name, String retail, String wholesale) {
        Product product = new Product(); product.setId(id); product.setName(name);
        product.setRetailPrice(new BigDecimal(retail));
        product.setWholesalePrice(wholesale == null ? null : new BigDecimal(wholesale));
        return product;
    }
}
