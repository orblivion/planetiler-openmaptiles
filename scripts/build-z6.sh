#!/usr/bin/env bash
#
# Build IIAB's z0-z6 OpenMapTiles extract with the low-zoom profile enabled.
#
# Environment overrides:
#   AREA=planet                 Geofabrik area name (used when OSM_PATH/OSM_URL are unset)
#   OSM_PATH=/path/planet.pbf   Local OSM extract
#   OSM_URL=https://...         Remote OSM extract
#   MAXZOOM=6                   Highest zoom written
#   RENDER_MAXZOOM=14           Keep above MAXZOOM so z6 uses normal z6 simplification
#   OUT=data/planet_z0-z6.mbtiles
#   LOW_ZOOM_PROFILE=config/low-zoom-z6.yml
#   SIMPLIFY_TOLERANCE=0.1      Tile-pixel tolerance below render maxzoom
#   MIN_FEATURE_SIZE=1          Tile-pixel minimum size below render maxzoom
#   DOWNLOAD=true               Download missing sources
#   JAR=target/...-with-deps.jar
#
# Any extra arguments are passed through to planetiler after these defaults.

set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

AREA="${AREA:-planet}"
MAXZOOM="${MAXZOOM:-6}"
RENDER_MAXZOOM="${RENDER_MAXZOOM:-14}"
OUT="${OUT:-data/planet_z0-z${MAXZOOM}.mbtiles}"
LOW_ZOOM_PROFILE="${LOW_ZOOM_PROFILE:-config/low-zoom-z6.yml}"
SIMPLIFY_TOLERANCE="${SIMPLIFY_TOLERANCE:-0.1}"
MIN_FEATURE_SIZE="${MIN_FEATURE_SIZE:-1}"

if [[ ! -f "$LOW_ZOOM_PROFILE" && "$LOW_ZOOM_PROFILE" != classpath:* ]]; then
  echo "Low-zoom profile not found: $LOW_ZOOM_PROFILE" >&2
  exit 1
fi

JAR="${JAR:-}"
if [[ -z "$JAR" ]]; then
  JAR="$(find target -maxdepth 1 -name '*with-deps.jar' -print -quit 2>/dev/null || true)"
fi
if [[ -z "$JAR" || ! -f "$JAR" ]]; then
  echo "Building planetiler-openmaptiles..."
  ./mvnw -q -DskipTests package
  JAR="$(find target -maxdepth 1 -name '*with-deps.jar' -print -quit)"
fi

args=(
  --force
  --maxzoom="$MAXZOOM"
  # Keep this above MAXZOOM: at the render maxzoom Planetiler switches to
  # high-detail overzoom settings, which is the opposite of what we want.
  --render-maxzoom="$RENDER_MAXZOOM"
  --low-zoom-profile="$LOW_ZOOM_PROFILE"
  --simplify-tolerance="$SIMPLIFY_TOLERANCE"
  --min-feature-size="$MIN_FEATURE_SIZE"
  --mbtiles="$OUT"
)

if [[ "${DOWNLOAD:-false}" == "true" ]]; then
  args+=(--download)
fi

if [[ -n "${OSM_PATH:-}" ]]; then
  args+=(--osm_path="$OSM_PATH")
elif [[ -n "${OSM_URL:-}" ]]; then
  args+=(--osm_url="$OSM_URL")
else
  args+=(--area="$AREA")
fi

echo "Running: java -jar $JAR ${args[*]}"
exec java ${JAVA_OPTS:-} -jar "$JAR" "${args[@]}" "$@"
