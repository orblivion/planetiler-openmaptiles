package org.openmaptiles.config;

import com.onthegomap.planetiler.config.PlanetilerConfig;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;

/**
 * Optional low-zoom overrides loaded from a YAML file.
 * <p>
 * The profile is a nested YAML mapping that gets flattened to dot-separated keys, for example:
 *
 * <pre>
 * landcover:
 *   minzoom: 6
 * landuse:
 *   class:
 *     industrial:
 *       minzoom: 6
 * </pre>
 *
 * becomes {@code landcover.minzoom=6} and {@code landuse.class.industrial.minzoom=6}.
 * <p>
 * Use it with {@code --low-zoom-profile=config/low-zoom-z6.yml}. Without that argument every getter returns its
 * default, so normal OpenMapTiles output is unchanged.
 */
public final class LowZoomConfig {

  public static final String ARGUMENT = "low_zoom_profile|low-zoom-profile";
  private static final Logger LOGGER = LoggerFactory.getLogger(LowZoomConfig.class);
  private static final LowZoomConfig EMPTY = new LowZoomConfig("<defaults>", Map.of());
  private static final Map<String, LowZoomConfig> CACHE = new ConcurrentHashMap<>();

  private final String source;
  private final Map<String, Object> values;

  private LowZoomConfig(String source, Map<String, Object> values) {
    this.source = source;
    this.values = values;
  }

  /** Returns the low-zoom profile configured for {@code config}, or an empty profile if none was requested. */
  public static LowZoomConfig get(PlanetilerConfig config) {
    String path = config.arguments().getString(ARGUMENT, "YAML file with low-zoom layer overrides", "").trim();
    if (path.isEmpty()) {
      return EMPTY;
    }
    return CACHE.computeIfAbsent(path, LowZoomConfig::load);
  }

  private static LowZoomConfig load(String path) {
    try (InputStream stream = open(path)) {
      LoaderOptions options = new LoaderOptions();
      options.setMaxAliasesForCollections(1_000);
      Object root = new Yaml(new SafeConstructor(options)).load(stream);
      Map<String, Object> flattened = new LinkedHashMap<>();
      flatten("", root, flattened);
      LOGGER.info("Loaded low-zoom profile {} with {} settings", path, flattened.size());
      return new LowZoomConfig(path, Collections.unmodifiableMap(flattened));
    } catch (IOException e) {
      throw new UncheckedIOException("Unable to read low-zoom profile " + path, e);
    } catch (RuntimeException e) {
      throw new IllegalArgumentException("Unable to parse low-zoom profile " + path + ": " + e.getMessage(), e);
    }
  }

  private static InputStream open(String path) throws IOException {
    if (path.startsWith("classpath:")) {
      String resource = path.substring("classpath:".length());
      InputStream stream =
        LowZoomConfig.class.getResourceAsStream(resource.startsWith("/") ? resource : "/" + resource);
      if (stream == null) {
        throw new IllegalArgumentException("Low-zoom profile resource not found: " + resource);
      }
      return stream;
    }
    return Files.newInputStream(Path.of(path));
  }

  private static void flatten(String prefix, Object value, Map<String, Object> result) {
    if (value instanceof Map<?, ?> map) {
      for (var entry : map.entrySet()) {
        String key = String.valueOf(entry.getKey());
        flatten(prefix.isEmpty() ? key : prefix + "." + key, entry.getValue(), result);
      }
    } else if (value instanceof List<?> list) {
      result.put(normalize(prefix), List.copyOf(list));
    } else if (value != null) {
      result.put(normalize(prefix), value);
    }
  }

  private static String normalize(String key) {
    return key.trim().toLowerCase(Locale.ROOT).replace('-', '_');
  }

  /** Returns the source path this profile was loaded from, or {@code <defaults>}. */
  public String source() {
    return source;
  }

  public boolean has(String key) {
    return values.containsKey(normalize(key));
  }

  public int getInt(String key, int defaultValue) {
    Object value = values.get(normalize(key));
    if (value == null) {
      return defaultValue;
    }
    if (value instanceof Number number) {
      return number.intValue();
    }
    try {
      return Integer.parseInt(value.toString().trim());
    } catch (NumberFormatException e) {
      throw invalid(key, value, "an integer");
    }
  }

  public double getDouble(String key, double defaultValue) {
    Object value = values.get(normalize(key));
    return value == null ? defaultValue : toDouble(key, value);
  }

  /** Returns the configured value, or {@code null} if it was not set. */
  public Double getDouble(String key) {
    Object value = values.get(normalize(key));
    return value == null ? null : toDouble(key, value);
  }

  private static double toDouble(String key, Object value) {
    if (value instanceof Number number) {
      return number.doubleValue();
    }
    try {
      return Double.parseDouble(value.toString().trim());
    } catch (NumberFormatException e) {
      throw invalid(key, value, "a number");
    }
  }

  public boolean getBoolean(String key, boolean defaultValue) {
    Object value = values.get(normalize(key));
    if (value == null) {
      return defaultValue;
    }
    if (value instanceof Boolean bool) {
      return bool;
    }
    return switch (value.toString().trim().toLowerCase(Locale.ROOT)) {
      case "true", "yes", "on", "1" -> true;
      case "false", "no", "off", "0" -> false;
      default -> throw invalid(key, value, "a boolean");
    };
  }

  public String getString(String key, String defaultValue) {
    Object value = values.get(normalize(key));
    return value == null ? defaultValue : value.toString();
  }

  /** Returns a configured comma-separated string or YAML list as a set. */
  public Set<String> getStringSet(String key, Set<String> defaultValue) {
    Object value = values.get(normalize(key));
    if (value == null) {
      return defaultValue;
    }
    if (value instanceof List<?> list) {
      Set<String> result = new LinkedHashSet<>();
      for (Object item : list) {
        String string = String.valueOf(item).trim();
        if (!string.isEmpty()) {
          result.add(string);
        }
      }
      return Collections.unmodifiableSet(result);
    }
    if (value instanceof String string) {
      if (string.isBlank()) {
        return Set.of();
      }
      Set<String> result = Arrays.stream(string.split(","))
        .map(String::trim)
        .filter(item -> !item.isEmpty())
        .collect(Collectors.toCollection(LinkedHashSet::new));
      return Collections.unmodifiableSet(result);
    }
    return Set.of(value.toString());
  }

  private static IllegalArgumentException invalid(String key, Object value, String expected) {
    return new IllegalArgumentException("Low-zoom setting " + key + " must be " + expected + ", was: " + value);
  }

  // visible for tests
  static void clearCache() {
    CACHE.clear();
  }
}
