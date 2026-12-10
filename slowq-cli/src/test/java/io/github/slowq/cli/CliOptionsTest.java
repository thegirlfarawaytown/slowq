package io.github.slowq.cli;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CliOptionsTest {

    @Test
    void parsesAnalyzeSubcommand() throws Exception {
        Main.Options o = Main.Options.parse(new String[]{"analyze", "slow.log", "--top", "5", "--json"});
        assertEquals("slow.log", o.file);
        assertEquals(5, o.top);
        assertEquals("mysql", o.dbType);
        assertTrue(o.json);
        assertTrue(o.parameterizeLimit);
    }

    @Test
    void parsesPositionalFileWithoutSubcommand() throws Exception {
        Main.Options o = Main.Options.parse(new String[]{"slow.log", "--parameterize-limit", "false"});
        assertEquals("slow.log", o.file);
        assertFalse(o.parameterizeLimit);
    }

    @Test
    void parsesFormatOption() throws Exception {
        assertTrue(Main.Options.parse(new String[]{"f.log", "--format", "json"}).json);
        assertFalse(Main.Options.parse(new String[]{"f.log", "--format", "text"}).json);
    }

    @Test
    void missingFileThrows() {
        assertThrows(Main.UsageException.class, () -> Main.Options.parse(new String[]{"--json"}));
    }

    @Test
    void helpThrowsHelpRequested() {
        assertThrows(Main.HelpRequested.class, () -> Main.Options.parse(new String[]{"--help"}));
    }

    @Test
    void unknownOptionThrows() {
        assertThrows(Main.UsageException.class,
                () -> Main.Options.parse(new String[]{"f.log", "--bogus"}));
    }
}