package ru.sklad.app;

import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import java.util.Optional;
import java.util.function.Consumer;
import ru.sklad.app.entity.*;
import ru.sklad.app.repository.UserRepository;
import ru.sklad.app.config.AccountPrincipal;
import ru.sklad.app.config.AccessRevisionFilter;
import ru.sklad.app.util.SecurityUtils;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.access.AccessDeniedException;

class AccessRevisionTest {
    UserRepository users; SecurityUtils security; User user; Shop shop;
    @BeforeEach void setup() {
        users=mock(UserRepository.class); security=new SecurityUtils(users);
        shop=new Shop(); shop.setId(1L); shop.setName("A");
        user=new User(); user.setId(10L); user.setUsername("seller"); user.setPassword("test-hash"); user.setRole("SELLER"); user.setShop(shop);
        when(users.findById(10L)).thenAnswer(i -> Optional.of(user));
        when(users.countCurrentAccess(anyLong(),anyString())).thenAnswer(i -> user.isEnabled() && user.getAccessRevision().equals(i.getArgument(1)) ? 1L : 0L);
        login();
    }
    void login() { var p=new AccountPrincipal(user,true); SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(p,null,p.getAuthorities())); }
    @AfterEach void clear() { SecurityContextHolder.clearContext(); }
    @Test void reusedUsernameNeverChangesIdentity() {
        user.setUsername("renamed");
        User foreign=new User(); foreign.setId(20L); foreign.setUsername("seller");
        when(users.findForSecurityByUsername("seller")).thenReturn(Optional.of(foreign));
        assertThrows(AccessDeniedException.class,security::getCurrentUser);
        verify(users,never()).findForSecurityByUsername(anyString());
    }
    @Test void everyAccessChangeRevokesOldPrincipal() {
        for (Consumer<User> change : java.util.List.<Consumer<User>>of(
                u -> u.setPassword("changed"), u -> u.setUsername("changed"),
                u -> u.setRole("ADMIN"),u -> u.setEnabled(false),u -> { Shop b=new Shop();b.setId(2L);u.setShop(b); })) {
            user.setEnabled(true); login(); change.accept(user);
            assertThrows(AccessDeniedException.class,security::getCurrentUser);
        }
    }
    @Test void blockedSuperAdminIsRejected() {
        user.setRole("SUPER_ADMIN");user.setShop(null);login();user.setEnabled(false);
        assertThrows(AccessDeniedException.class,security::getCurrentUser);
    }
    @Test void legacySessionRequiresLogin() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("seller","",java.util.List.of()));
        assertThrows(AccessDeniedException.class,security::getCurrentUser);
    }
    @Test void httpSessionIsInvalidatedAfterReset() throws Exception {
        var request=new org.springframework.mock.web.MockHttpServletRequest();
        var session=new org.springframework.mock.web.MockHttpSession();request.setSession(session);
        session.setAttribute("SPRING_SECURITY_CONTEXT",SecurityContextHolder.getContext());
        user.setPassword("reset");
        var response=new org.springframework.mock.web.MockHttpServletResponse();
        var chain=mock(jakarta.servlet.FilterChain.class);
        new AccessRevisionFilter(security).doFilter(request,response,chain);
        assertEquals(401,response.getStatus());assertTrue(session.isInvalid());verifyNoInteractions(chain);
    }
    @Test void currentAccountWorks() { assertEquals(10L,security.getCurrentUser().getId()); }
    @Test void delegatedAccountChecksBothActorAndTarget() {
        User actor=user;actor.setRole("ADMIN");var actorPrincipal=new AccountPrincipal(actor,true);
        User target=new User();target.setId(11L);target.setUsername("target");target.setPassword("test-hash");target.setRole("SELLER");target.setShop(shop);
        when(users.findById(11L)).thenAnswer(i -> Optional.of(target));
        when(users.countCurrentAccess(anyLong(),anyString())).thenAnswer(i -> {
            User current=Long.valueOf(10L).equals(i.getArgument(0))?actor:target;
            return current.isEnabled() && current.getAccessRevision().equals(i.getArgument(1)) ? 1L : 0L;
        });
        var delegated=new AccountPrincipal(target,true,actorPrincipal);
        var auth=UsernamePasswordAuthenticationToken.authenticated(delegated,null,delegated.getAuthorities());
        assertEquals(11L,security.validate(auth).getId());
        actor.setEnabled(false);assertThrows(AccessDeniedException.class,()->security.validate(auth));
        actor.setEnabled(true);
        delegated=new AccountPrincipal(target,true,new AccountPrincipal(actor,true));
        var fresh=UsernamePasswordAuthenticationToken.authenticated(delegated,null,delegated.getAuthorities());
        target.setRole("ADMIN");assertThrows(AccessDeniedException.class,()->security.validate(fresh));
    }}
