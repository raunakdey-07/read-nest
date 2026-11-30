package com.readnest.crypto;

import com.readnest.config.ProductionChecks;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** Loads KYC_ENCRYPTION_KEY at start-up. On a real server (APP_ENV=prod) a missing or development key stops the start. */
@Component
public class CryptoConfig {

    private static final Logger log = LoggerFactory.getLogger(CryptoConfig.class);

    public CryptoConfig(@Value("${app.crypto.kyc-key:}") String key, @Value("${app.env:dev}") String env) {
        String k = key == null || key.isBlank() ? FieldCrypto.DEV_KEY : key.trim();
        if (ProductionChecks.isProd(env) && FieldCrypto.DEV_KEY.equals(k)) {
            throw new IllegalStateException("Set KYC_ENCRYPTION_KEY (base64 of 32 random bytes) before starting in production. "
                    + "Make one with: openssl rand -base64 32");
        }
        FieldCrypto.useKey(k);
        if (FieldCrypto.DEV_KEY.equals(k)) log.info("KYC fields use the development encryption key (fine on a laptop)");
    }
}
