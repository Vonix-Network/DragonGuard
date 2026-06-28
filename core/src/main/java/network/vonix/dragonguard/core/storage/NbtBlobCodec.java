package network.vonix.dragonguard.core.storage;

import java.util.Base64;

/** Opaque base64 envelope for NBT blobs in JSON export/import. */
final class NbtBlobCodec {
    private NbtBlobCodec() {}

    static String encode(byte[] blob) {
        return blob == null ? "" : Base64.getEncoder().encodeToString(blob);
    }

    static byte[] decode(String s) {
        if (s == null || s.isEmpty()) return new byte[0];
        return Base64.getDecoder().decode(s);
    }
}
