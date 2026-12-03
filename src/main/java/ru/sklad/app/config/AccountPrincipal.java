package ru.sklad.app.config;

import java.util.Objects;
import ru.sklad.app.entity.User;

/** Immutable identity and access revision captured only at authentication time. */
public final class AccountPrincipal extends org.springframework.security.core.userdetails.User {
    private final Long userId;
    private final String revision;
    private AccountPrincipal actor;
    public AccountPrincipal(User user, boolean active, AccountPrincipal actor) { this(user,active); this.actor=actor; }
    public AccountPrincipal actor() { return actor; }
    public AccountPrincipal(User user, boolean active) {
        super(user.getUsername(), user.getPassword(), active, true, true, true,
                org.springframework.security.core.authority.AuthorityUtils.createAuthorityList("ROLE_" + user.getRole()));
        userId = user.getId(); revision = user.getAccessRevision();
    }
    public String revision() { return revision; }
    public Long userId() { return userId; }
    public boolean matches(User user) { return Objects.equals(revision, user.getAccessRevision()); }
}
