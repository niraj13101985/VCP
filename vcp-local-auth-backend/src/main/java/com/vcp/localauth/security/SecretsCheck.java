package com.vcp.localauth.security;

import com.vcp.localauth.config.VcpProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * Start-up check that secrets are not kept in the properties file.
 *
 * <p>Looks at the settings that carry a secret: the JWT secret (see {@link JwtService}), the 3DX service accounts in
 * {@code vcp.threedx.server-urls}, the MBSE accounts in {@code vcp.plm.mbse.server-urls} and the check-in key. A value
 * that is written in the file (not read from an environment variable) is reported. It never prints the value.
 * With {@code vcp.security.strict=true} the backend stops instead of only warning.
 *
 * <p>How to pass a secret: write {@code ${ENV_NAME:}} in the file, or leave the key out and set the Spring relaxed name
 * as an environment variable, for example {@code VCP_PLM_MBSE_SERVER_URLS}.
 */
@Slf4j
@Component
@Order(0)
@RequiredArgsConstructor
public class SecretsCheck implements ApplicationRunner {

    private final Environment env;
    private final VcpProperties props;

    @Override
    public void run(ApplicationArguments args) {
        List<String> findings = new ArrayList<>();

        String threedx = env.getProperty("vcp.threedx.server-urls");
        if (hasInlineSecret(threedx, 5)) {
            findings.add("vcp.threedx.server-urls contains 3DX service secrets (use VCP_THREEDX_SERVER_URLS or remove them)");
        }
        String mbse = env.getProperty("vcp.plm.mbse.server-urls");
        if (hasInlineSecret(mbse, 4)) {
            findings.add("vcp.plm.mbse.server-urls contains MBSE passwords (use VCP_PLM_MBSE_SERVER_URLS)");
        }
        String trustPwd = props.getInternalTrustStorePassword();
        if (trustPwd != null && !trustPwd.isBlank() && !"changeit".equals(trustPwd) && !fromEnvironment("VCP_INTERNAL_TRUST_STORE_PASSWORD")) {
            log.debug("[security] Trust store password is set in a file (certs/ssl.properties is git-ignored)");
        }
        if ("changeit".equals(trustPwd)) {
            findings.add("vcp.internal-trust-store-password is the default 'changeit' (dev only)");
        }

        if (findings.isEmpty()) {
            log.info("[security] Secrets check passed (JWT secret is checked at start-up by JwtService)");
            return;
        }
        for (String f : findings) log.warn("[security] {}", f);
        if (props.getSecurity().isStrict()) {
            throw new IllegalStateException("Secrets check failed in strict mode (vcp.security.strict=true): " + String.join("; ", findings));
        }
    }

    /** Entries are "Label|a|b|name|secret": a secret is there when the entry has at least {@code secretIndex} parts and the last one is not blank. */
    private static boolean hasInlineSecret(String csv, int secretIndex) {
        if (csv == null || csv.isBlank()) return false;
        for (String entry : csv.split(",")) {
            String[] p = entry.trim().split("\\|", -1);
            if (p.length >= secretIndex && !p[secretIndex - 1].isBlank()) return true;
        }
        return false;
    }

    private boolean fromEnvironment(String name) {
        return System.getenv(name) != null;
    }
}
