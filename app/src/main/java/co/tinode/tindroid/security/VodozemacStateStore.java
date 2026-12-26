package co.tinode.tindroid.security;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;

/**
 * Encrypts Vodozemac pickle JSON before it can be stored in app-private storage.
 *
 * The returned byte array is the only representation callers should persist.
 * Never log, upload, or place raw pickle JSON in Tinode messages or preferences.
 */
public final class VodozemacStateStore {
    private VodozemacStateStore() { }

    public static byte[] seal(String pickleJson, String accountScope)
            throws GeneralSecurityException {
        if (pickleJson == null || pickleJson.isEmpty()) {
            throw new IllegalArgumentException("Vodozemac state is required");
        }
        return E2eeCryptoEngine.protectLocalState(
                pickleJson.getBytes(StandardCharsets.UTF_8), accountScope);
    }

    public static String open(byte[] protectedState, String accountScope)
            throws GeneralSecurityException {
        byte[] clear = E2eeCryptoEngine.unprotectLocalState(protectedState, accountScope);
        return new String(clear, StandardCharsets.UTF_8);
    }
}
