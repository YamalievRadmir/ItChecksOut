package ru.sklad.app.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.aop.support.DefaultPointcutAdvisor;
import org.springframework.aop.support.StaticMethodMatcherPointcut;
import org.aopalliance.intercept.MethodInterceptor;
import ru.sklad.app.util.SecurityUtils;

@Configuration
public class AccessGuardConfiguration {
    @Bean public DefaultPointcutAdvisor currentAccountAdvisor(SecurityUtils security) {
        var pointcut = new StaticMethodMatcherPointcut() {
            public boolean matches(java.lang.reflect.Method method, Class<?> type) {
                return type.getPackageName().equals("ru.sklad.app.service");
            }
        };
        var advisor = new DefaultPointcutAdvisor(pointcut, (MethodInterceptor) invocation -> {
            security.getCurrentUser();
            return invocation.proceed();
        });
        advisor.setOrder(-100);
        return advisor;
    }
}
