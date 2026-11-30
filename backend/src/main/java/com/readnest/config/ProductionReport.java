package com.readnest.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.List;

/** On a real server (APP_ENV=prod), lists at start-up the settings that real users will notice are missing. */
@Component
public class ProductionReport implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(ProductionReport.class);

    private final boolean prod;
    private final String mailHost;
    private final String razorpayKeyId;
    private final List<String> corsOrigins;
    private final boolean adminSignupOpen;
    private final int adminPort;
    private final List<String> scale;

    public ProductionReport(@Value("${app.env:dev}") String env,
                            @Value("${spring.mail.host:}") String mailHost,
                            @Value("${app.razorpay.key-id:}") String razorpayKeyId,
                            @Value("${app.cors.origins}") List<String> corsOrigins,
                            @Value("${app.admin.invite-code}") String inviteCode,
                            @Value("${app.admin-port:0}") int adminPort,
                            @Value("${spring.datasource.url:}") String datasourceUrl,
                            @Value("${app.storage.type:local}") String storageType,
                            @Value("${app.redis.url:}") String redisUrl,
                            @Value("${app.jwt.expiry-minutes:1440}") long jwtMinutes) {
        this.scale = ProductionChecks.scaleWarnings(PostgresSupport.isPostgres(datasourceUrl), storageType, redisUrl, jwtMinutes);
        this.prod = ProductionChecks.isProd(env);
        this.mailHost = mailHost;
        this.razorpayKeyId = razorpayKeyId;
        this.corsOrigins = corsOrigins;
        this.adminSignupOpen = ProductionChecks.adminSignupOpen(env, inviteCode);
        this.adminPort = adminPort;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (adminPort > 0) log.info("Admin API is served only on port {} (students and owners use the main port)", adminPort);
        if (!prod) return;
        log.info("ReadNest is running in PRODUCTION mode");
        if (!adminSignupOpen) log.info("Admin sign-up is closed (set ADMIN_INVITE_CODE to a secret value to open it)");
        for (String w : ProductionChecks.warnings(mailHost, razorpayKeyId, corsOrigins)) log.warn("PRODUCTION: {}", w);
        for (String w : scale) log.warn("PRODUCTION: {}", w);
    }
}
