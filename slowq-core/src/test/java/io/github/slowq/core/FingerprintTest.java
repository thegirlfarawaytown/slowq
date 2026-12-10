package io.github.slowq.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FingerprintTest {

    @Test
    void prefixAndLength() {
        String fp = Fingerprint.of("select * from t where id = ?");
        assertTrue(fp.startsWith("v1:"), fp);
        assertEquals(19, fp.length());
    }

    @Test
    void deterministic() {
        assertEquals(Fingerprint.of("select 1"), Fingerprint.of("select 1"));
    }

    @Test
    void distinctForDifferentTemplates() {
        assertEquals(false, Fingerprint.of("select 1").equals(Fingerprint.of("select 2")));
    }
}