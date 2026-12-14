package com.roamplan.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Arrays;
import java.util.Base64;

/**
 * Locates the Astra secure connect bundle. The file may be the zip itself or the zip encoded as
 * base64 text — needed on hosts whose secret stores accept text only (e.g. Render Secret Files).
 * A base64 bundle is decoded once into an owner-only temporary file that is deleted on exit.
 *
 * <p>Error messages name the file but never include its contents.
 */
final class AstraBundle {

    private static final byte[] ZIP_MAGIC = {'P', 'K', 3, 4};

    private AstraBundle() {
    }

    static Path resolve(String location) {
        Path path = Path.of(location);
        byte[] bytes;
        try {
            bytes = Files.readAllBytes(path);
        } catch (IOException e) {
            throw new IllegalStateException("Astra secure connect bundle not readable: " + path);
        }
        if (isZip(bytes)) {
            return path;
        }
        byte[] zip;
        try {
            zip = Base64.getMimeDecoder().decode(new String(bytes, StandardCharsets.US_ASCII).strip());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("Astra secure connect bundle is neither a zip nor base64 text: " + path);
        }
        if (!isZip(zip)) {
            throw new IllegalStateException("Astra secure connect bundle (base64) does not decode to a zip: " + path);
        }
        try {
            Path tmp = FileSystems.getDefault().supportedFileAttributeViews().contains("posix")
                    ? Files.createTempFile("astra-bundle", ".zip",
                            PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")))
                    : Files.createTempFile("astra-bundle", ".zip");
            tmp.toFile().deleteOnExit();
            Files.write(tmp, zip);
            return tmp;
        } catch (IOException e) {
            throw new IllegalStateException("Could not write the decoded Astra bundle to a temporary file");
        }
    }

    private static boolean isZip(byte[] bytes) {
        return bytes.length >= ZIP_MAGIC.length && Arrays.equals(bytes, 0, ZIP_MAGIC.length, ZIP_MAGIC, 0, ZIP_MAGIC.length);
    }
}
