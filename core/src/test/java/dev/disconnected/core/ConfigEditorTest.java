package dev.disconnected.core;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class ConfigEditorTest {
    @Test
    void settingAWeightSwitchesToACustomLayoutThatKeepsEverythingElse() {
        String out = ConfigEditor.set(ConfigFile.DEFAULT_TEXT, "types.organic.weight", "50");
        ConfigFile.Loaded l = ConfigFile.parse(out);
        assertTrue(l.ok());
        assertEquals("custom", l.preset());
        assertEquals(50, l.layout().mix().of(IslandType.ORGANIC).weight());
        assertEquals(Mix.defaults().of(IslandType.RUGGED), l.layout().mix().of(IslandType.RUGGED));
    }

    @Test
    void disableTypeDensityClusterFrequencyAndGaps() {
        String t = ConfigEditor.set(ConfigFile.DEFAULT_TEXT, "types.massive.enabled", "false");
        t = ConfigEditor.set(t, "density", "0.7");
        t = ConfigEditor.set(t, "clusterFrequency", "2.0");
        t = ConfigEditor.set(t, "island.minHGap", "6");
        t = ConfigEditor.set(t, "maxVGap", "30");
        t = ConfigEditor.set(t, "types.fragment.maxWidth", "40");
        IslandConfig c = ConfigFile.parse(t).layout();
        assertFalse(c.mix().of(IslandType.MASSIVE).enabled());
        assertEquals(0.7, c.density());
        assertEquals(2.0, c.mix().clusterFrequency());
        assertEquals(6, c.minHGap());
        assertEquals(30, c.maxVGap());
        assertEquals(40, c.mix().of(IslandType.FRAGMENT).maxWidth());
    }

    @Test
    void invalidValuesAreRefusedAndNothingIsReturned() {
        assertThrows(IllegalArgumentException.class, () -> ConfigEditor.set(ConfigFile.DEFAULT_TEXT, "types.organic.weight", "abc"));
        assertThrows(IllegalArgumentException.class, () -> ConfigEditor.set(ConfigFile.DEFAULT_TEXT, "types.nothing.weight", "1"));
        assertThrows(IllegalArgumentException.class, () -> ConfigEditor.set(ConfigFile.DEFAULT_TEXT, "types.organic.minWidth", "90"));
        assertThrows(IllegalArgumentException.class, () -> ConfigEditor.set(ConfigFile.DEFAULT_TEXT, "bogus", "1"));
        assertThrows(IllegalArgumentException.class, () -> ConfigEditor.set(ConfigFile.DEFAULT_TEXT, "density", "9"));
    }

    @Test
    void resetRestoresDefaultLayoutButKeepsGameplaySwitches() {
        String t = ConfigEditor.set(ConfigFile.DEFAULT_TEXT, "types.rugged.weight", "0");
        t = ConfigEditor.set(t, "fluidBudget", "500");
        ConfigFile.Loaded l = ConfigFile.parse(ConfigEditor.resetLayout(t));
        assertEquals("varied", l.preset());
        assertEquals(IslandConfig.varied(), l.layout());
        assertEquals(500, l.fluidBudget());
    }

    @Test
    void legacyPresetCanBeCustomisedToo() {
        String legacy = ConfigFile.DEFAULT_TEXT.replace("\"varied\"", "\"classic_3d\"");
        ConfigFile.Loaded l = ConfigFile.parse(ConfigEditor.set(legacy, "island.minHGap", "8"));
        assertTrue(l.ok());
        assertFalse(l.layout().mixed());
        assertEquals(8, l.layout().minHGap());
    }
}
