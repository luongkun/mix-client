package mix.client.mixui.management.security;

/** Selects the native credential store available on the current desktop OS. */
public final class PlatformCredentialProtector implements AccountTokenStore.Protector {
    private final AccountTokenStore.Protector delegate;

    public PlatformCredentialProtector() {
        String os = System.getProperty("os.name", "").toLowerCase(java.util.Locale.ROOT);
        if (os.contains("win")) {
            delegate = new WindowsDpapiProtector();
        } else if (os.contains("linux")) {
            delegate = new LinuxSecretToolProtector();
        } else {
            delegate = new UnsupportedProtector();
        }
    }

    @Override
    public String protect(String token) throws Exception {
        return delegate.protect(token);
    }

    @Override
    public String unprotect(String protectedToken) throws Exception {
        return delegate.unprotect(protectedToken);
    }

    private static final class UnsupportedProtector implements AccountTokenStore.Protector {
        @Override public String protect(String token) { throw new IllegalStateException("OS credential protection is unavailable"); }
        @Override public String unprotect(String token) { throw new IllegalStateException("OS credential protection is unavailable"); }
    }
}
