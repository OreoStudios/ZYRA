#!/usr/bin/env bash
# Builds data/knowledge.jsonl.gz from a CustomiZer checkout. Run it for every CustomiZer release.
# Usage: scripts/index.sh <CustomiZer checkout> [folder with the public HTML docs] [add-on checkout ...]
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
# Optional add-on checkouts after the docs folder (CZNetworkVelocity, CutomiZer-Geyser, CustomiZerMC-API, CustomiZer-IRIS,
# DISCORDBOT-MARKETPLACE...). Write "path#dir1,dir2" to index only those source folders (relative to the checkout);
# otherwise every src/main/java in it is indexed. Code joins the private code index; the README (without an upstream
# project's README that a fork appends after its own), default configs and docs/customizer join the documentation.
sources=("$checkout/customizer-plugin/src/main/java")
for spec in "${@:3}"; do
  addon=${spec%%#*}
  addon=$(cd "$addon" && { pwd -W 2>/dev/null || pwd; })
  if [[ "$spec" == *"#"* ]]; then
    IFS=, read -ra dirs <<< "${spec#*#}"
    for dir in "${dirs[@]}"; do sources+=("$addon/$dir"); done
  else
    while IFS= read -r dir; do sources+=("$dir"); done < <(find "$addon" -maxdepth 5 -type d -path "*/src/main/java" -not -path "*/node_modules/*" -not -path "*/build/*" -not -path "*/target/*")
  fi
  # Copied under the add-on's name, so its config.yml is never mistaken for CustomiZer's own.
  docs="$(mktemp -d)/$(basename "$addon")"; mkdir -p "$docs"
  [ -f "$addon/README.md" ] && awk '/[Uu]pstream/{up=1} up && /^---$/{exit} {print}' "$addon/README.md" > "$docs/README.md"
  (cd "$addon" && find . -maxdepth 6 \( -path "*/src/main/resources/config.yml" -o -path "*/src/main/resources/extension.yml" -o -path "./docs/customizer/*.md" \) \
      -not -path "*/build/*" -not -path "*/target/*" -exec cp --parents {} "$docs/" \;)
  published+=("$(cd "$docs" && { pwd -W 2>/dev/null || pwd; })")
done
cd "$(dirname "$0")/.."
export ZYRA_INDEX_PUBLISHED=$(IFS=,; echo "${published[*]}")
export ZYRA_INDEX_SOURCE=$(IFS=,; echo "${sources[*]}")
export ZYRA_INDEX_VERSION=$(sed -n 's:.*<version>\(BETA[^<]*\|[0-9][^<]*\)</version>.*:\1:p' "$checkout/pom.xml" | head -1)
exec "${JAVA_HOME:+$JAVA_HOME/bin/}java" -jar target/zyra-0.1.0-SNAPSHOT.jar --spring.profiles.active=index
