package dev.disconnected.core;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class ConfigFileTest {
    @Test
    void defaultTextIsValidClassic() {
        ConfigFile.Loaded l = ConfigFile.parse(ConfigFile.DEFAULT_TEXT);
        assertTrue(l.ok(), l.errors().toString());
        assertEquals(IslandConfig.classic(), l.layout());
    }

    @Test
    void everyPresetIsValid() {
        for (String name : Presets.names()) {
            assertNull(Presets.get(name).validate(), name);
        }
    }

    @Test
    void invalidValuesAreReportedNotFixed() {
        ConfigFile.Loaded l = ConfigFile.parse("{\"preset\":\"custom\",\"island\":{\"minWidth\":40,\"maxWidth\":8}}");
        assertFalse(l.ok());
        assertFalse(ConfigFile.parse("{\"preset\":\"nope\"}").ok());
        assertFalse(ConfigFile.parse("not json").ok());
        assertFalse(ConfigFile.parse("{\"preset\":\"custom\",\"island\":{\"minWidth\":-1}}").ok());
    }

    @Test
    void customRangesWork() {
        ConfigFile.Loaded l = ConfigFile.parse("{\"preset\":\"custom\",\"island\":{\"minWidth\":20,\"maxWidth\":20}}");
        assertTrue(l.ok(), l.errors().toString());
        assertEquals(20, l.layout().minWidth());
    }

    @Test
    void encodeRoundTrips() {
        for (String name : Presets.names()) {
            assertEquals(Presets.get(name), IslandConfig.decode(Presets.get(name).encode()));
        }
    }
}
