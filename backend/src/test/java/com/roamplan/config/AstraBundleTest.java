package com.roamplan.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AstraBundleTest {

    @TempDir
    Path dir;

    /** A tiny dummy zip - not a real bundle. */
    private static byte[] dummyZip() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(out)) {
            zip.putNextEntry(new ZipEntry("config.json"));
            zip.write("{\"dummy\":true}".getBytes());
            zip.closeEntry();
        }
        return out.toByteArray();
    }

    @Test
    void usesARealZipAsIs() throws Exception {
        Path zip = Files.write(dir.resolve("bundle.zip"), dummyZip());
        assertThat(AstraBundle.resolve(zip.toString())).isEqualTo(zip);
    }

    @Test
    void decodesBase64TextIncludingLineBreaks() throws Exception {
        byte[] zip = dummyZip();
        String b64 = Base64.getMimeEncoder().encodeToString(zip) + "\n";   // wrapped lines, trailing newline
        Path text = Files.writeString(dir.resolve("bundle.b64"), b64);

        Path decoded = AstraBundle.resolve(text.toString());

        assertThat(decoded).isNotEqualTo(text);
        assertThat(Files.readAllBytes(decoded)).isEqualTo(zip);
    }

    @Test
    void rejectsMissingOrInvalidFilesWithoutEchoingContents() throws Exception {
        assertThatThrownBy(() -> AstraBundle.resolve(dir.resolve("missing.zip").toString()))
                .hasMessageContaining("not readable");

        Path junk = Files.writeString(dir.resolve("junk.txt"), "SENSITIVE-not base64 !!");
        assertThatThrownBy(() -> AstraBundle.resolve(junk.toString()))
                .hasMessageContaining("junk.txt").hasMessageNotContaining("SENSITIVE");

        Path notZip = Files.writeString(dir.resolve("notzip.b64"), Base64.getEncoder().encodeToString("hello".getBytes()));
        assertThatThrownBy(() -> AstraBundle.resolve(notZip.toString()))
                .hasMessageContaining("does not decode to a zip");
    }
}
