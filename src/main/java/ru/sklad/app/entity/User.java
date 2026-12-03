package ru.sklad.app.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

@Entity
@Table(name = "app_users")
@Getter
@Setter
public class User {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false, columnDefinition = "varchar(36) default 'legacy'")
    @Setter(lombok.AccessLevel.NONE)
    private String accessRevision = java.util.UUID.randomUUID().toString();
    private void revoke() { accessRevision = java.util.UUID.randomUUID().toString(); }
    public void setUsername(String value) { if (!java.util.Objects.equals(username,value)) revoke(); username=value; }
    public void setPassword(String value) { if (!java.util.Objects.equals(password,value)) revoke(); password=value; }
    public void setRole(String value) { if (!java.util.Objects.equals(role,value)) revoke(); role=value; }
    public void setEnabled(boolean value) { if (enabled!=value) revoke(); enabled=value; }
    public void setShop(Shop value) { if (!java.util.Objects.equals(shop==null?null:shop.getId(),value==null?null:value.getId())) revoke(); shop=value; }

    @Column(nullable = false, unique = true, length = 50)
    private String username;
    @Column(nullable = false, length = 100)
    private String password;
    @Column(nullable = false)
    private String role;
    private boolean enabled = true;
    @Column(length = 40)
    private String themePreference;
    @ManyToOne
    @JoinColumn(name = "shop_id")
    private Shop shop;
}