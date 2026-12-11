package org.openmaptiles.config;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.onthegomap.planetiler.config.Arguments;
import com.onthegomap.planetiler.config.PlanetilerConfig;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LowZoomConfigTest {

  @TempDir
  Path tmpDir;

  @BeforeEach
  void clearCache() {
    LowZoomConfig.clearCache();
  }

  @Test
  void noProfileUsesDefaults() {
    LowZoomConfig lowZoom = LowZoomConfig.get(PlanetilerConfig.defaults());
    assertFalse(lowZoom.has("landcover.minzoom"));
    assertEquals(7, lowZoom.getInt("landcover.minzoom", 7));
    assertEquals(0.5, lowZoom.getDouble("landcover.min_pixel_size", 0.5), 1e-9);
  }

  @Test
  void loadsNestedYamlFromFile() throws IOException {
    Path profile = tmpDir.resolve("profile.yml");
    Files.writeString(profile, """
      landcover:
        minzoom: 6
      landuse:
        class:
          industrial:
            minzoom: 6
            min_pixel_size: 0.25
      transportation:
        classes: [primary, secondary]
      waterway:
        important:
          include_canals: true
      """);

    LowZoomConfig lowZoom = LowZoomConfig.get(configFor(profile));

    assertEquals(profile.toString(), lowZoom.source());
    assertEquals(6, lowZoom.getInt("landcover.minzoom", 7));
    assertEquals(6, lowZoom.getInt("landuse.class.industrial.minzoom", 9));
    assertEquals(0.25, lowZoom.getDouble("landuse.class.industrial.min_pixel_size", 1), 1e-9);
    assertEquals(Set.of("primary", "secondary"),
      lowZoom.getStringSet("transportation.classes", Set.of()));
    assertEquals(true, lowZoom.getBoolean("waterway.important.include_canals", false));
  }

  @Test
  void iiabZ6ProfileLoads() {
    LowZoomConfig lowZoom = LowZoomConfig.get(configFor(Path.of("config/low-zoom-z6.yml")));
    assertEquals(6, lowZoom.getInt("landcover.minzoom", 7));
    assertEquals(6, lowZoom.getInt("landuse.class.industrial.minzoom", 9));
    assertEquals(6, lowZoom.getInt("place.minzoom.town", 7));
    assertEquals(6, lowZoom.getInt("transportation.minzoom.primary", 7));
    assertEquals(6, lowZoom.getInt("transportation.minzoom.rail_main", 8));
    assertEquals(6, lowZoom.getInt("waterway.minzoom.important", 9));
    assertTrue(lowZoom.getBoolean("waterway.important.include_canals", false));
  }

  @Test
  void loadsProfileFromClasspath() {
    LowZoomConfig lowZoom = LowZoomConfig.get(configFor("classpath:low-zoom-test.yml"));
    assertEquals("classpath:low-zoom-test.yml", lowZoom.source());
    assertEquals(2, lowZoom.getInt("landcover.minzoom", 7));
    assertEquals(4, lowZoom.getInt("landuse.class.residential.minzoom", 9));
  }

  @Test
  void missingValueUsesDefaultAndOptionalDoubleIsNull() {
    LowZoomConfig lowZoom = LowZoomConfig.get(configFor("classpath:low-zoom-test.yml"));
    assertEquals(11, lowZoom.getInt("transportation.minzoom.secondary", 11));
    assertNull(lowZoom.getDouble("transportation.minzoom.secondary"));
  }

  @Test
  void invalidValueFailsWithSettingName() throws IOException {
    Path profile = tmpDir.resolve("bad.yml");
    Files.writeString(profile, """
      landcover:
        minzoom: not-a-number
      """);
    LowZoomConfig lowZoom = LowZoomConfig.get(configFor(profile));
    IllegalArgumentException error =
      assertThrows(IllegalArgumentException.class, () -> lowZoom.getInt("landcover.minzoom", 7));
    assertEquals("Low-zoom setting landcover.minzoom must be an integer, was: not-a-number",
      error.getMessage());
  }

  private static PlanetilerConfig configFor(Path profile) {
    return configFor(profile.toString());
  }

  private static PlanetilerConfig configFor(String profile) {
    return PlanetilerConfig.from(Arguments.of(Map.of(
      "low_zoom_profile", profile
    )));
  }
}
