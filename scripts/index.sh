#!/usr/bin/env bash
# Builds data/knowledge.jsonl.gz from a CustomiZer checkout. Run it for every CustomiZer release.
# Usage: scripts/index.sh <CustomiZer checkout> [folder with the public HTML docs]
set -euo pipefail
checkout=$(cd "$1" && { pwd -W 2>/dev/null || pwd; })
resources="$checkout/customizer-plugin/src/main/resources"
# Only what customers can already read: guides, bundled packs and files the plugin writes to their server.
published=("$checkout/docs/guides" "$checkout/docs/shadergui" "$checkout/docs/entity-engine.md"
  "$resources/packs" "$resources/templates" "$resources/plugin.yml" "$resources/config.yml"
  "$resources/settings.yml" "$resources/messages.yml" "$resources/reforge.yml" "$resources/lang/en.yml")
for pack in "$checkout"/Showcase/*/showcase_*/; do published+=("${pack%/}"); done
for guide in "$checkout"/docs/creature-*.md "$checkout"/docs/{companion-huds,cinematic-sessions,wild-animals,polygon-mesh-models}.md; do published+=("$guide"); done
if [ $# -gt 1 ]; then published+=("$(cd "$2" && { pwd -W 2>/dev/null || pwd; })"); fi
cd "$(dirname "$0")/.."
export ZYRA_INDEX_PUBLISHED=$(IFS=,; echo "${published[*]}")
export ZYRA_INDEX_SOURCE="$checkout/customizer-plugin/src/main/java"
export ZYRA_INDEX_VERSION=$(sed -n 's:.*<version>\(BETA[^<]*\|[0-9][^<]*\)</version>.*:\1:p' "$checkout/pom.xml" | head -1)
exec "${JAVA_HOME:+$JAVA_HOME/bin/}java" -jar target/zyra-0.1.0-SNAPSHOT.jar --spring.profiles.active=index
