package ru.sklad.app;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import ru.sklad.app.entity.Shop;
import ru.sklad.app.repository.*;
import ru.sklad.app.controller.PublicCatalogController;
import ru.sklad.app.config.CatalogPublicationMigration;
class CatalogPublicationTest {
 @Test void newShopIsPrivate() { assertFalse(new Shop().getPublicCatalogEnabled()); }
 @Test void privateCatalogReturns404WithoutReadingProducts() {
  var shops=mock(ShopRepository.class);var catalog=mock(PublicCatalogRepository.class);
  when(shops.findById(2L)).thenReturn(java.util.Optional.of(new Shop()));
  var error=assertThrows(org.springframework.web.server.ResponseStatusException.class,()->new PublicCatalogController(catalog,shops).catalog(2L));
  assertEquals(404,error.getStatusCode().value());verifyNoInteractions(catalog);
 }
 @Test void legacyOptInIsOneTimeAndDoesNotApplyToNewShops() {
  var db=new org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseBuilder().generateUniqueName(true).setType(org.springframework.jdbc.datasource.embedded.EmbeddedDatabaseType.H2).build();
  try {
   var jdbc=new org.springframework.jdbc.core.JdbcTemplate(db);
   jdbc.execute("create table shops(id bigint primary key, public_catalog_enabled boolean)");
   jdbc.update("insert into shops values(1,null),(2,null),(3,false)");
   var migration=new CatalogPublicationMigration(jdbc);migration.run(null);
   assertEquals(Boolean.TRUE,jdbc.queryForObject("select public_catalog_enabled from shops where id=2",Boolean.class));
   assertEquals(Boolean.FALSE,jdbc.queryForObject("select public_catalog_enabled from shops where id=1",Boolean.class));
   jdbc.update("update shops set public_catalog_enabled=false where id=2");migration.run(null);
   assertEquals(Boolean.FALSE,jdbc.queryForObject("select public_catalog_enabled from shops where id=2",Boolean.class));
  } finally {db.shutdown();}
 }
 @Test void onlyOwnerOrSuperAdminCanPublish() {
  var shops=mock(ShopRepository.class);var security=mock(ru.sklad.app.util.SecurityUtils.class);
  var own=new Shop();own.setId(1L);var other=new Shop();other.setId(2L);
  when(shops.findById(1L)).thenReturn(java.util.Optional.of(own));when(shops.findById(2L)).thenReturn(java.util.Optional.of(other));
  var actor=new ru.sklad.app.entity.User();actor.setRole("ADMIN");actor.setShop(own);when(security.getCurrentUser()).thenReturn(actor);
  var service=new ru.sklad.app.service.CatalogPublicationService(shops,security);
  service.setPublished(1L,true);assertTrue(own.getPublicCatalogEnabled());
  assertThrows(org.springframework.security.access.AccessDeniedException.class,()->service.setPublished(2L,true));assertFalse(other.getPublicCatalogEnabled());
  actor.setRole("SELLER");assertThrows(org.springframework.security.access.AccessDeniedException.class,()->service.setPublished(1L,false));
  actor.setRole("SUPER_ADMIN");actor.setShop(null);service.setPublished(2L,true);assertTrue(other.getPublicCatalogEnabled());
 }}
