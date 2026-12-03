package ru.sklad.app.service;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.security.access.AccessDeniedException;
import ru.sklad.app.repository.ShopRepository;
import ru.sklad.app.util.SecurityUtils;
@Service
public class CatalogPublicationService {
    private final ShopRepository shops;
    private final SecurityUtils security;
    public CatalogPublicationService(ShopRepository shops, SecurityUtils security) { this.shops=shops; this.security=security; }
    @Transactional
    public void setPublished(Long shopId, boolean published) {
        var actor=security.getCurrentUser();
        if(actor==null || !("SUPER_ADMIN".equals(actor.getRole()) || ("ADMIN".equals(actor.getRole()) && actor.getShop()!=null && actor.getShop().getId().equals(shopId))))
            throw new AccessDeniedException("Shop owner required");
        var shop=shops.findById(shopId).orElseThrow();
        shop.setPublicCatalogEnabled(published);
    }
}
