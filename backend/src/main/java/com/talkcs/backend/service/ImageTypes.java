package com.talkcs.backend.service;

import java.util.Set;

/**
 * Image types accepted as avatars. The type is taken from the file's first bytes, never from
 * what the client claims, so a file such as an SVG with a script can never be served as an image.
 */
public final class ImageTypes {

    public static final Set<String> ALLOWED = Set.of("image/png", "image/jpeg", "image/gif", "image/webp");

    private ImageTypes() {
    }

    /** The raster image type of the bytes, or null if they are not PNG, JPEG, GIF or WebP. */
    public static String detect(byte[] b) {
        if (b == null) return null;
        if (startsWith(b, 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A)) return "image/png";
        if (startsWith(b, 0xFF, 0xD8, 0xFF)) return "image/jpeg";
        if (startsWith(b, 'G', 'I', 'F', '8')) return "image/gif";
        if (b.length >= 12 && startsWith(b, 'R', 'I', 'F', 'F')
                && b[8] == 'W' && b[9] == 'E' && b[10] == 'B' && b[11] == 'P') return "image/webp";
        return null;
    }

    private static boolean startsWith(byte[] b, int... prefix) {
        if (b.length < prefix.length) return false;
        for (int i = 0; i < prefix.length; i++) {
            if ((b[i] & 0xFF) != prefix[i]) return false;
        }
        return true;
    }
}
