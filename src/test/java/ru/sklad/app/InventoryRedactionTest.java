package ru.sklad.app;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.math.BigDecimal;
import ru.sklad.app.entity.Inventory;
import ru.sklad.app.repository.*;
import ru.sklad.app.service.*;
import ru.sklad.app.util.InventoryData;
class InventoryRedactionTest {
 @Test void sellerReceivesNoPurchaseCostOrLostProfitAndStoredSnapshotIsUnchanged() {
  var inventories=mock(InventoryRepository.class);var permission=mock(PermissionService.class);
  var service=new InventoryService(mock(ProductRepository.class),inventories,mock(AuditService.class));
  org.springframework.test.util.ReflectionTestUtils.setField(service,"permissions",permission);
  var record=new Inventory();record.setItemsData(InventoryData.encode(java.util.List.of(new InventoryData.Item(1L,"Item",BigDecimal.TEN,BigDecimal.ONE,new BigDecimal("73.41"),new BigDecimal("120")))));
  when(inventories.findAllByOrderByInventoryDateDescIdDesc()).thenReturn(java.util.List.of(record));
  var item=InventoryData.decode(service.history().get(0).getItemsData()).get(0);
  assertNull(item.purchase());assertNull(item.cost());assertNull(item.lostProfit());assertEquals(BigDecimal.ONE,item.actual());assertEquals(new BigDecimal("120"),item.retail());
  assertEquals(new BigDecimal("73.41"),InventoryData.decode(record.getItemsData()).get(0).purchase());
  when(permission.hasPermission("canSeePurchasePrice")).thenReturn(true);
  assertEquals(new BigDecimal("73.41"),InventoryData.decode(service.history().get(0).getItemsData()).get(0).purchase());
 }
}
