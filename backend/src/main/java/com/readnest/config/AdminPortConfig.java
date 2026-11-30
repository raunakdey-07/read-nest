package com.readnest.config;

import org.apache.catalina.connector.Connector;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.embedded.tomcat.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Opens a second port for the admin API (app.admin-port, default 8082 on a laptop).
 *   8080  students and library owners (and everything else)
 *   8082  admin: the only port where /api/admin/** answers
 * Set ADMIN_PORT=0 to serve everything on one port (tests, Render).
 */
@Configuration
public class AdminPortConfig {

    @Bean
    public WebServerFactoryCustomizer<TomcatServletWebServerFactory> adminConnector(@Value("${app.admin-port:0}") int adminPort) {
        return factory -> {
            if (adminPort <= 0) return;
            Connector connector = new Connector(TomcatServletWebServerFactory.DEFAULT_PROTOCOL);
            connector.setPort(adminPort);
            factory.addAdditionalTomcatConnectors(connector);
        };
    }

    @Bean
    public FilterRegistrationBean<AdminPortFilter> adminPortFilter(@Value("${app.admin-port:0}") int adminPort) {
        FilterRegistrationBean<AdminPortFilter> reg = new FilterRegistrationBean<>(new AdminPortFilter(adminPort));
        reg.addUrlPatterns("/api/*");
        reg.setOrder(-200);   // before Spring Security (-100), so a blocked call never reaches the login check
        return reg;
    }
}
