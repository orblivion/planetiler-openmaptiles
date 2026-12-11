package org.openmaptiles.layers;

import static com.onthegomap.planetiler.TestUtils.assertSubmap;

import com.onthegomap.planetiler.FeatureCollector;
import com.onthegomap.planetiler.TestUtils;
import com.onthegomap.planetiler.config.Arguments;
import com.onthegomap.planetiler.config.PlanetilerConfig;
import com.onthegomap.planetiler.reader.SourceFeature;
import com.onthegomap.planetiler.stats.Stats;
import java.util.Map;
import java.util.stream.StreamSupport;
import org.junit.jupiter.api.Test;
import org.openmaptiles.OpenMapTilesProfile;

class LowZoomProfileTest extends AbstractLayerTest {

  private final PlanetilerConfig lowZoomParams =
    PlanetilerConfig.from(Arguments.of(Map.of("low_zoom_profile", "classpath:low-zoom-test.yml")));
  private final OpenMapTilesProfile lowZoomProfile =
    new OpenMapTilesProfile(translations, lowZoomParams, Stats.inMemory());
  private final FeatureCollector.Factory lowZoomFeatures = new FeatureCollector.Factory(lowZoomParams, stats);

  @Test
  void landcoverCanStartAtZ6() {
    assertSubmap(Map.of(
      "_layer", "landcover",
      "class", "wood",
      "_minzoom", 2
    ), feature("landcover", 13, polygonFeature(Map.of("natural", "wood"))));
  }

  @Test
  void landuseClassMinZoomAndPixelSizeCanBeOverridden() {
    assertSubmap(Map.of(
      "_layer", "landuse",
      "class", "industrial",
      "_minzoom", 3,
      "_minpixelsize", 0.5d
    ), feature("landuse", 13, polygonFeature(Map.of("landuse", "industrial"))));

    assertSubmap(Map.of(
      "_layer", "landuse",
      "class", "residential",
      "_minzoom", 4,
      "_minpixelsize", 0.2d
    ), feature("landuse", 13, polygonFeature(Map.of("landuse", "residential"))));
  }

  @Test
  void unrankedCityAndTownMinZoomsCanBeOverridden() {
    assertSubmap(Map.of(
      "_layer", "place",
      "class", "city",
      "_minzoom", 5
    ), feature("place", 13, pointFeature(Map.of("place", "city", "name", "City"))));

    assertSubmap(Map.of(
      "_layer", "place",
      "class", "town",
      "_minzoom", 6
    ), feature("place", 13, pointFeature(Map.of("place", "town", "name", "Town"))));
  }

  @Test
  void roadAndRailMinZoomsCanBeOverridden() {
    assertSubmap(Map.of(
      "_layer", "transportation",
      "class", "primary",
      "_minzoom", 7
    ), feature("transportation", 13, lineFeature(Map.of("highway", "primary"))));

    assertSubmap(Map.of(
      "_layer", "transportation",
      "class", "rail",
      "_minzoom", 8
    ), feature("transportation", 13, lineFeature(Map.of("railway", "rail", "usage", "main"))));
  }

  @Test
  void roadNameMinZoomCanBeOverridden() {
    assertSubmap(Map.of(
      "_layer", "transportation_name",
      "class", "trunk",
      "_minzoom", 9
    ), feature("transportation_name", 13, lineFeature(Map.of(
      "highway", "trunk",
      "name", "Trunk Road"
    ))));
  }

  @Test
  void pointLayerMinZoomsCanBeOverridden() {
    assertSubmap(Map.of(
      "_layer", "mountain_peak",
      "_minzoom", 10
    ), feature("mountain_peak", 13, pointFeature(Map.of(
      "natural", "peak",
      "ele", "100"
    ))));

    assertSubmap(Map.of(
      "_layer", "aeroway",
      "_minzoom", 11
    ), feature("aeroway", 13, lineFeature(Map.of("aeroway", "runway"))));

    assertSubmap(Map.of(
      "_layer", "aerodrome_label",
      "class", "international",
      "_minzoom", 12
    ), feature("aerodrome_label", 13, pointFeature(Map.of(
      "aeroway", "aerodrome",
      "name", "Airport",
      "aerodrome", "international",
      "iata", "ABC"
    ))));
    assertSubmap(Map.of(
      "_layer", "aerodrome_label",
      "_minzoom", 13
    ), feature("aerodrome_label", 13, pointFeature(Map.of("aeroway", "aerodrome"))));
  }

  @Test
  void waterwayImportantMinZoomAndCanalInclusionCanBeOverridden() {
    assertSubmap(Map.of(
      "_layer", "waterway",
      "class", "river",
      "_minzoom", 14
    ), feature("waterway", 13, lineFeature(Map.of(
      "waterway", "river",
      "name", "River"
    ))));

    assertSubmap(Map.of(
      "_layer", "waterway",
      "class", "canal",
      "_minzoom", 14
    ), feature("waterway", 13, lineFeature(Map.of(
      "waterway", "canal",
      "name", "Canal"
    ))));

    assertSubmap(Map.of(
      "_layer", "waterway",
      "class", "river",
      "_minzoom", 12
    ), feature("waterway", 13, lineFeature(Map.of("waterway", "river"))));
  }

  @Test
  void waterNamePointPixelSizeCanBeOverridden() {
    assertSubmap(Map.of(
      "_layer", "water_name",
      "class", "lake",
      "_minpixelsize", 4d
    ), feature("water_name", 12, polygonFeatureWithArea(1, Map.of(
      "natural", "water",
      "name", "Lake"
    ))));
  }

  private Map<String, Object> feature(String layer, int zoom, SourceFeature source) {
    FeatureCollector collector = lowZoomFeatures.get(source);
    lowZoomProfile.processFeature(source, collector);
    return StreamSupport.stream(collector.spliterator(), false)
      .filter(feature -> feature.getLayer().equals(layer))
      .map(feature -> TestUtils.toMap(feature, zoom))
      .findFirst()
      .orElseThrow(() -> new AssertionError("No " + layer + " feature"));
  }
}
