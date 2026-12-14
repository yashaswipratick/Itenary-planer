package com.roamplan.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AstraTokenTest {

    // Dummy value only - never real credentials in tests.
    private static final String DUMMY = "AstraCS" + ":dummy:0000";

    @TempDir
    Path dir;

    @Test
    void readsTokenFromAstraJsonDownload() throws Exception {
        Path f = Files.writeString(dir.resolve("token.json"),
                "{\"clientId\":\"x\",\"secret\":\"y\",\"token\":\"" + DUMMY + "\",\"roles\":[]}");
        assertThat(AstraToken.resolve("", f.toString())).isEqualTo(DUMMY);
    }

    @Test
    void readsTokenFromPlainTextFile() throws Exception {
        Path f = Files.writeString(dir.resolve("token.txt"), "  " + DUMMY + "\n");
        assertThat(AstraToken.resolve(null, f.toString())).isEqualTo(DUMMY);
    }

    @Test
    void directValueWinsOverFile() {
        assertThat(AstraToken.resolve(DUMMY, "/does/not/matter")).isEqualTo(DUMMY);
    }

    @Test
    void errorsNeverContainFileContents() throws Exception {
        Path f = Files.writeString(dir.resolve("bad.json"), "{\"token\":\"not-a-token-SENSITIVE\"}");
        assertThatThrownBy(() -> AstraToken.resolve("", f.toString()))
                .hasMessageContaining("bad.json")
                .hasMessageNotContaining("SENSITIVE");
        assertThatThrownBy(() -> AstraToken.resolve("", dir.resolve("missing.json").toString()))
                .hasMessageContaining("not readable");
        assertThatThrownBy(() -> AstraToken.resolve("", ""))
                .hasMessageContaining("token-file");
    }
}
