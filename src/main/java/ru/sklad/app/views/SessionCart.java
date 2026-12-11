package ru.sklad.app.views;

import org.springframework.stereotype.Component;
import com.vaadin.flow.spring.annotation.VaadinSessionScope;
import ru.sklad.app.entity.Product;
import java.math.*;
import java.util.*;

/** One checkout per Vaadin session, shared by successive SalesView instances. */
@Component
@VaadinSessionScope
public class SessionCart {
    private final Map<Long, CartItem> items = new LinkedHashMap<>();
    private double discountValue;
    private String discountType = "%";
    private boolean discountApplied;
    private String paymentMethod = "Наличные";
    private boolean wholesale;
    private String owner;
    public Map<Long, CartItem> getItems() {
        var authentication = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        String current = authentication == null ? "" : ru.sklad.app.util.SecurityUtils.accountKey();
        if (owner != null && !owner.equals(current)) {
            items.clear(); discountValue = 0; discountType = "%"; discountApplied = false; paymentMethod = "Наличные"; wholesale = false;
        }
        owner = current;
        return items;
    }
    public double getDiscountValue() { return discountValue; }
    public String getDiscountType() { return discountType; }
    public boolean isDiscountApplied() { return discountApplied; }
    public String getPaymentMethod() { return paymentMethod; }
    public boolean isWholesale() { return wholesale; }
    public void settings(double value, String type, boolean applied, String payment) {
        discountValue=value; discountType=type; discountApplied=applied;
        if(payment!=null) paymentMethod=payment;
    }
    public void wholesale(boolean value) { wholesale = value; }
    public static class CartItem {
        final Product product;
        BigDecimal price;
        BigDecimal retailPrice;
        BigDecimal wholesalePrice;
        BigDecimal quantity = BigDecimal.ONE;
        boolean wholesaleSelected;
        boolean valid = true;
        CartItem(Product product) {
            this.product=product; this.retailPrice=product.getRetailPrice(); this.wholesalePrice=product.getWholesalePrice();
            this.price=this.retailPrice;
        }
        void price(BigDecimal value) { this.price=value; }
        void quantity(BigDecimal value) { this.quantity=value; }
        BigDecimal quantity() { return quantity; }
        BigDecimal price() { return price; }
        boolean isWholesale(boolean wholeCart) { return wholeCart || wholesaleSelected; }
        BigDecimal activePrice(boolean wholeCart) { return isWholesale(wholeCart) ? wholesalePrice : retailPrice; }
        boolean wholesaleSelected() { return wholesaleSelected; }
        void wholesaleSelected(boolean selected) { wholesaleSelected = selected; }
        Product product() { return product; }
        boolean valid() { return valid; }
        void valid(boolean value) { valid=value; }
        BigDecimal sum() { return price == null ? null : price.multiply(quantity).setScale(2,RoundingMode.HALF_UP); }
    }
}
