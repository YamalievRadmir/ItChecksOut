package ru.sklad.app.util;

import ru.sklad.app.entity.Product;

import java.math.BigDecimal;
import java.util.Objects;

/** Consistent product name and package-weight text for lists and selectors. */
public final class ProductDisplayLabel {
    private ProductDisplayLabel() {}

    public static String of(Product product) {
        return product == null ? "" : of(product.getName(), product.getPackageWeightKg());
    }

    public static String of(String name, BigDecimal packageWeightKg) {
        String productName = Objects.toString(name, "");
        if (packageWeightKg == null) return productName;
        String weight = packageWeightKg.stripTrailingZeros().toPlainString().replace('.', ',');
        return productName + " — " + weight + " кг";
    }
}
