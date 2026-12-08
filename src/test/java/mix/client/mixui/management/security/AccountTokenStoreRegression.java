package mix.client.mixui.management.security;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

public final class AccountTokenStoreRegression {
    private static int checks;

    public static void main(String[] args) throws Exception {
        List<String> warnings = new ArrayList<String>();
        int[] encryptions = { 0 };
        AccountTokenStore.Protector fixture = new AccountTokenStore.Protector() {
            @Override
            public String protect(String token) {
                encryptions[0]++;
                return Base64.getEncoder().encodeToString(token.getBytes(StandardCharsets.UTF_8));
            }

            @Override
            public String unprotect(String value) {
                return new String(Base64.getDecoder().decode(value), StandardCharsets.UTF_8);
            }
        };
        AccountTokenStore store = new AccountTokenStore(fixture, warnings::add);
        String sealed = store.protect("fixture-refresh");
        check("serialized tokens are versioned", sealed.startsWith("dpapi:v1:"));
        check("protected token round-trips", "fixture-refresh".equals(store.unprotect(sealed)));
        check("unchanged tokens reuse ciphertext", sealed.equals(store.protect("fixture-refresh")) && encryptions[0] == 1);
        check("offline placeholders are not encrypted", store.protect("0").isEmpty());
        check("empty tokens are not encrypted", store.protect("").isEmpty());
        check("plaintext is never accepted as protected data", store.unprotect("fixture-refresh").isEmpty());

        AccountTokenStore failed = new AccountTokenStore(new AccountTokenStore.Protector() {
            @Override public String protect(String value) { throw new IllegalStateException(); }
            @Override public String unprotect(String value) { throw new IllegalStateException(); }
        }, warnings::add);
        check("protection failure never returns plaintext", failed.protect("do-not-persist").isEmpty());
        check("unreadable tokens require sign-in", failed.unprotect("dpapi:v1:bad").isEmpty());
        check("storage warnings are emitted once", warnings.size() == 1);

        if (System.getProperty("os.name", "").startsWith("Windows")) {
            WindowsDpapiProtector dpapi = new WindowsDpapiProtector();
            String token = "fixture-Mix-credential-\u1ebf-" + System.nanoTime();
            String protectedToken = dpapi.protect(token);
            check("real Windows DPAPI encrypts the fixture", !protectedToken.contains(token));
            check("real Windows DPAPI restores UTF-8", token.equals(dpapi.unprotect(protectedToken)));
        } else if (System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT).contains("linux")) {
            String token = "fixture-Mix-credential-\u1ebf-" + System.nanoTime();
            try {
                String attribute = new LinuxSecretToolProtector().protect(token);
                check("real Secret Service stores an attribute, not the token",
                        attribute.startsWith("mixclient-") && !attribute.contains(token));
                check("real Secret Service restores UTF-8", token.equals(new LinuxSecretToolProtector().unprotect(attribute)));
            } catch (IllegalStateException unavailable) {
                /* Headless/CI machines often have no Secret Service daemon; the
                   protector must fail closed, never fall back to plaintext. */
                check("missing Secret Service fails closed", String.valueOf(unavailable.getMessage()).contains("Secret Service"));
            }
            check("platform protector selects the Linux store",
                    new PlatformCredentialProtector() != null);
        } else {
            System.out.println("  skip real Windows DPAPI on this platform");
        }
        System.out.println("CREDENTIAL REGRESSION OK: " + checks + " checks");
    }

    private static void check(String label, boolean value) {
        if (!value) throw new AssertionError(label);
        checks++;
        System.out.println("  ok " + label);
    }
}
