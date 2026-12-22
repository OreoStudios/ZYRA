package fr.oreostudios.zyra.generation;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.stream.Collectors;
import java.util.zip.*;
import org.yaml.snakeyaml.*;
import org.yaml.snakeyaml.constructor.SafeConstructor;

/**
 * Checks a source pack against the documented compact format and says what to fix, in the words a
 * server owner needs. Native files under configs/ are only checked for valid YAML: their engines
 * accept more than the reference lists, and a false alarm is worse than sending people to
 * {@code /cz pack validate}.
 */
public final class PackLinter {
    private static final int MAX_ARCHIVE = 25 * 1024 * 1024, MAX_CONTENT = 100 * 1024 * 1024, MAX_FILES = 4096, MAX_YAML = 2 * 1024 * 1024;
    private static final Map<String, Set<String>> FIELDS = Map.of(
            "item", Set.of("id", "type", "name", "material", "texture", "preset", "attributes"),
            "block", Set.of("id", "type", "name", "texture", "break_with", "drop_self"),
            "furniture", Set.of("id", "type", "name", "material", "texture", "model", "hitbox", "solid", "sit_height", "placeable_on"),
            "armor", Set.of("id", "type", "name", "texture", "slot", "armor_set", "layers", "color", "armor", "toughness"),
            "wearable", Set.of("id", "type", "name", "material", "texture", "model", "slot"));
    private static final Set<String> ENTITY_FIELDS = Set.of("id", "type", "name", "model", "preset", "behavior", "health",
            "damage", "skills", "advanced", "base-entity");
    private static final Set<String> TRIGGERS = Set.of("timer", "spawn", "damaged", "attack", "death", "target", "interact", "health", "manual");
    private static final Set<String> MENU_ACTIONS = Set.of("close", "refresh", "next_page", "previous_page", "select", "unlock",
            "equip", "unequip", "give", "open_menu", "message", "sound", "player_command", "console_command", "worn_animation");
    private static final Set<String> MATERIALS = materials();

    /** Reads an uploaded ZIP without touching the disk. */
    public List<String> check(byte[] archive) {
        if (archive.length > MAX_ARCHIVE) return List.of("The archive is larger than 25 MiB.");
        Map<String, byte[]> files = new TreeMap<>();
        Set<String> names = new HashSet<>();
        int total = 0;
        try (var zip = new ZipInputStream(new ByteArrayInputStream(archive), StandardCharsets.UTF_8)) {
            for (ZipEntry entry; (entry = zip.getNextEntry()) != null; ) {
                String name = entry.getName();
                if (name.length() > 240 || name.startsWith("/") || name.contains("\\") || name.contains(":")
                        || Arrays.asList(name.split("/")).contains("..")) return List.of("The archive contains an unsafe path.");
                if (entry.isDirectory()) continue;
                if (!names.add(name.toLowerCase(Locale.ROOT))) return List.of("Two files differ only by upper and lower case: " + name);
                if (names.size() > MAX_FILES) return List.of("The archive holds more than " + MAX_FILES + " files.");
                byte[] content = zip.readNBytes(MAX_CONTENT - total + 1);
                total += content.length;
                if (total > MAX_CONTENT) return List.of("The unpacked archive is larger than 100 MiB.");
                files.put(name, content);
            }
        } catch (IOException | IllegalArgumentException e) {
            return List.of("This is not a readable ZIP archive.");
        }
        if (files.isEmpty()) return List.of("This is not a readable ZIP archive, or it is empty.");
        return check(withoutFolder(files));
    }

    private static Map<String, byte[]> withoutFolder(Map<String, byte[]> files) {
        if (files.containsKey("pack.yml")) return files;
        var folders = files.keySet().stream().map(n -> n.contains("/") ? n.substring(0, n.indexOf('/')) : "").collect(Collectors.toSet());
        if (folders.size() != 1 || folders.contains("")) return files;
        int prefix = folders.iterator().next().length() + 1;
        Map<String, byte[]> result = new TreeMap<>();
        files.forEach((name, content) -> result.put(name.substring(prefix), content));
        return result;
    }

    /** @param files paths relative to the pack folder */
    public List<String> check(Map<String, byte[]> files) {
        List<String> problems = new ArrayList<>();
        Map<String, Map<String, Object>> documents = new TreeMap<>();
        files.forEach((path, content) -> {
            if (!path.endsWith(".yml") && !path.endsWith(".yaml")) return;
            try {
                var document = parse(content);
                if (document != null) documents.put(path, document);
            } catch (RuntimeException e) {
                problems.add(path + ": invalid YAML, " + reason(e));
            }
        });
        var manifest = documents.get("pack.yml");
        if (manifest == null) {
            if (!files.containsKey("pack.yml")) problems.add("pack.yml is missing at the root of the pack. It needs at least `schema-version: 1` and `id`.");
            return problems;
        }
        if (!Integer.valueOf(1).equals(manifest.get("schema-version"))) problems.add("pack.yml: schema-version must be 1");
        if (!(manifest.get("id") instanceof String id) || !id.matches("[a-z0-9_][a-z0-9_.-]*"))
            problems.add("pack.yml: id must be lowercase and use a-z, 0-9, _, . or -");
        // Compact folders are not compiled for a pack that keeps its historical loading order.
        if (section(manifest, "compatibility").get("legacy-order") instanceof Boolean legacy && legacy) return problems;

        var context = new Context(files, new HashSet<>(), new HashSet<>(), new HashMap<>(), problems);
        documents.forEach((path, yaml) -> {
            if (path.startsWith("items/")) definitions(path, yaml, "items", problems).forEach((id, d) -> item(path, id, d, context));
        });
        documents.forEach((path, yaml) -> {
            if (path.startsWith("entities/") && "entity".equals(yaml.get("type"))) entity(path, yaml, context);
            if (path.startsWith("backpacks/")) backpack(path, yaml, context);
            if (path.startsWith("menus/")) definitions(path, yaml, "menus", problems).forEach((id, d) -> menu(path, id, d, context));
        });
        return problems;
    }

    private record Context(Map<String, byte[]> files, Set<String> ids, Set<String> textured, Map<String, String> layers, List<String> problems) {
        void require(boolean condition, String where, String message) {
            if (!condition) problems.add(where + ": " + message);
        }
    }

    private static void item(String path, String id, Map<String, Object> item, Context c) {
        String at = path + " (" + id + ")";
        c.require(id.matches("[a-z0-9_-]+"), at, "the id must use a-z, 0-9, _ and -");
        c.require(c.ids().add(id), at, "this id is already used in the pack");
        String type = item.get("type") == null ? "item" : String.valueOf(item.get("type"));
        Set<String> allowed = FIELDS.get(type);
        if (allowed == null) {
            c.require(false, at, "unknown type " + type + ", use one of " + new TreeSet<>(FIELDS.keySet()));
            return;
        }
        for (String key : item.keySet())
            c.require(allowed.contains(key), at, "field " + key + " does not exist for type " + type + ". Allowed: " + new TreeSet<>(allowed));
        String material = item.get("material") == null ? "sword".equals(item.get("preset")) ? "DIAMOND_SWORD" : "PAPER"
                : String.valueOf(item.get("material")).toUpperCase(Locale.ROOT);
        if (allowed.contains("material")) material(at, material, c);
        boolean model = item.containsKey("model"), texture = item.containsKey("texture");
        if (texture) {
            c.textured().add(id);
            texture(at, item.get("texture"), c);
        }
        switch (type) {
            case "item" -> {
                if (item.containsKey("preset")) c.require("sword".equals(item.get("preset")), at, "preset only accepts sword");
                if (item.containsKey("attributes"))
                    c.require((material.endsWith("_SWORD") || "sword".equals(item.get("preset"))) && item.get("attributes") instanceof Map<?, ?> a
                            && a.keySet().equals(Set.of("damage")) && a.get("damage") instanceof Number, at,
                            "attributes only accepts a numeric damage, and only on swords");
            }
            case "block" -> c.require(texture, at, "a block needs a texture");
            case "furniture" -> {
                c.require(texture != model, at, "set either texture or model");
                range(at, item, "sit_height", 0, 3, c);
                var hitbox = section(item, "hitbox");
                for (String axis : List.of("width", "height", "length")) range(at, hitbox, axis, 1, 8, c);
                if (item.get("placeable_on") instanceof List<?> places)
                    c.require(Set.of("floor", "walls", "ceiling").containsAll(places), at, "placeable_on accepts floor, walls and ceiling");
            }
            case "armor" -> {
                c.require(texture, at, "an armor piece needs an icon texture");
                c.require(Set.of("head", "chest", "legs", "feet").contains(String.valueOf(item.get("slot"))), at, "slot must be head, chest, legs or feet");
                range(at, item, "armor", 0, 30, c);
                range(at, item, "toughness", 0, 30, c);
                String set = String.valueOf(item.getOrDefault("armor_set", id));
                c.require(set.matches("[a-z0-9_]+"), at, "armor_set must use a-z, 0-9 and _");
                if (item.containsKey("layers")) {
                    c.require(c.layers().putIfAbsent(set, id) == null, at, "armor set " + set + " already declares its layers");
                    if (item.get("layers") instanceof List<?> layers && layers.size() == 2) layers.forEach(layer -> texture(at, layer, c));
                    else c.require(false, at, "layers must list exactly two textures");
                } else c.require(!item.containsKey("color"), at, "color belongs to the piece that declares the layers");
            }
            case "wearable" -> {
                c.require(texture != model, at, "set either texture or model");
                c.require(Set.of("hat", "back", "offhand").contains(String.valueOf(item.getOrDefault("slot", "hat"))), at, "slot must be hat, back or offhand");
            }
            default -> throw new IllegalStateException(type);
        }
    }

    private static void material(String at, String material, Context c) {
        if (MATERIALS.contains(material)) return;
        String last = material.substring(material.lastIndexOf('_') + 1);
        var similar = MATERIALS.stream().filter(m -> !last.isEmpty() && (m.equals(last) || m.endsWith("_" + last))).sorted().limit(5).toList();
        c.require(false, at, material + " is not a Minecraft item material" + (similar.isEmpty() ? "" : ", for example use " + String.join(", ", similar)));
    }

    private static void texture(String at, Object value, Context c) {
        String reference = String.valueOf(value);
        if (reference.contains(":")) return; // supplied by a dependency that is not in this archive
        boolean valid = reference.matches("[a-z0-9_./-]+\\.png") && !reference.startsWith("/") && !reference.contains("..");
        c.require(valid, at, "texture " + reference + " must be a lowercase .png path");
        if (!valid) return;
        long matches = c.files().keySet().stream().filter(name -> name.startsWith("textures/")
                && (reference.contains("/") ? name.equals("textures/" + reference) : name.endsWith("/" + reference))).count();
        c.require(matches == 1, at, matches == 0 ? "textures/" + reference + " does not exist" : "several textures are called " + reference);
    }

    private static void entity(String path, Map<String, Object> entity, Context c) {
        for (String key : entity.keySet())
            c.require(ENTITY_FIELDS.contains(key), path, "field " + key + " does not exist for an entity. Put native settings under advanced");
        c.require(String.valueOf(entity.get("id")).matches("[a-z0-9_-]+"), path, "id must use a-z, 0-9, _ and -");
        String model = String.valueOf(entity.get("model"));
        c.require(model.matches("[a-z0-9_-]+\\.(bbmodel|json|glb|gltf)"), path, "model must name a .bbmodel, .json, .glb or .gltf file");
        c.require(c.files().keySet().stream().filter(n -> n.startsWith("models/") && n.endsWith("/" + model)).count() == 1, path,
                "models/ must contain exactly one " + model);
        String base = String.valueOf(entity.getOrDefault("base-entity", "HUSK"));
        c.require(MATERIALS.contains(base.toUpperCase(Locale.ROOT) + "_SPAWN_EGG"), path, base + " is not a Minecraft mob");
        // Any other preset can come from presets/ or another pack, so only a pack without presets is certain.
        if (entity.containsKey("preset") && c.files().keySet().stream().noneMatch(n -> n.startsWith("presets/")))
            c.require(Set.of("companion", "hostile", "passive", "boss", "npc").contains(String.valueOf(entity.get("preset")))
                    || String.valueOf(entity.get("preset")).contains(":"), path, "preset must be companion, hostile, passive, boss or npc");
        for (String key : List.of("health", "damage")) range(path, entity, key, 0, 2048, c);
        section(entity, "skills").forEach((id, value) -> {
            String at = path + " (skill " + id + ")";
            if (!(value instanceof Map<?, ?> skill)) c.require(false, at, "expected a mapping");
            else {
                c.require(TRIGGERS.contains(String.valueOf(skill.get("trigger")).toLowerCase(Locale.ROOT)), at, "trigger must be one of " + new TreeSet<>(TRIGGERS));
                c.require(skill.get("actions") instanceof List<?> actions && !actions.isEmpty(), at, "actions must be a list");
            }
        });
    }

    private static void backpack(String path, Map<String, Object> backpack, Context c) {
        for (String key : backpack.keySet())
            c.require(Set.of("id", "type", "name", "item", "rows").contains(key), path, "field " + key + " does not exist for a backpack");
        c.require("backpack".equals(backpack.get("type")), path, "type must be backpack");
        c.require(String.valueOf(backpack.get("id")).matches("[a-z0-9_-]+"), path, "id must use a-z, 0-9, _ and -");
        c.require(backpack.get("rows") instanceof Integer rows && rows >= 1 && rows <= 6, path, "rows must be 1 to 6");
        boolean nativeItems = c.files().keySet().stream().anyMatch(n -> n.startsWith("configs/"));
        c.require(nativeItems || c.textured().contains(String.valueOf(backpack.get("item"))), path,
                "item must name a textured item of this pack, " + backpack.get("item") + " is not one");
    }

    private static void menu(String path, String id, Map<String, Object> menu, Context c) {
        String at = path + " (" + id + ")";
        c.require(id.matches("[a-z0-9_-]+"), at, "the id must use a-z, 0-9, _ and -");
        int rows = menu.get("rows") instanceof Integer value ? value : 0;
        c.require(rows >= 1 && rows <= 6, at, "rows must be 1 to 6");
        Set<Object> taken = new HashSet<>();
        section(menu, "buttons").forEach((name, value) -> {
            String where = at + " button " + name;
            if (!(value instanceof Map<?, ?> button)) {
                c.require(false, where, "expected a mapping");
                return;
            }
            List<?> slots = button.get("slots") instanceof List<?> many ? many : Collections.singletonList(button.get("slot"));
            for (Object slot : slots) {
                c.require(slot instanceof Integer s && s >= 0 && s < rows * 9, where, "slot " + slot + " is outside a " + rows * 9 + "-slot menu");
                c.require(taken.add(slot), where, "slot " + slot + " is used twice");
            }
            String item = String.valueOf(button.get("item"));
            if (!item.contains(":") && !item.contains("{"))
                material(where, item.toUpperCase(Locale.ROOT), c);
            if (button.get("click") instanceof List<?> actions)
                for (Object action : actions)
                    c.require(MENU_ACTIONS.contains(String.valueOf(action).split(":", 2)[0]), where, "unknown action " + action);
        });
    }

    /** A file holds one definition with an id, or several under a group key. */
    private static Map<String, Map<String, Object>> definitions(String path, Map<String, Object> yaml, String group, List<String> problems) {
        Map<String, Map<String, Object>> result = new LinkedHashMap<>();
        if (yaml.containsKey("id")) result.put(String.valueOf(yaml.get("id")), yaml);
        else if (yaml.keySet().equals(Set.of(group)) && yaml.get(group) instanceof Map<?, ?>)
            section(yaml, group).forEach((id, value) -> {
                if (value instanceof Map<?, ?>) result.put(id, section(section(yaml, group), id));
                else problems.add(path + " (" + id + "): expected a mapping");
            });
        else problems.add(path + ": expected an id, or a single " + group + ": mapping");
        return result;
    }

    private static void range(String at, Map<String, Object> source, String key, double min, double max, Context c) {
        if (source.containsKey(key))
            c.require(source.get(key) instanceof Number n && n.doubleValue() >= min && n.doubleValue() <= max, at,
                    key + " must be a number from " + (int) min + " to " + (int) max);
    }

    private static Map<String, Object> section(Map<String, Object> source, String key) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (source.get(key) instanceof Map<?, ?> map) map.forEach((k, v) -> result.put(String.valueOf(k), v));
        return result;
    }

    private static Map<String, Object> parse(byte[] content) {
        if (content.length > MAX_YAML) throw new IllegalArgumentException("the file is larger than 2 MiB");
        var options = new LoaderOptions();
        options.setAllowDuplicateKeys(false);
        options.setMaxAliasesForCollections(50);
        options.setNestingDepthLimit(50);
        options.setCodePointLimit(MAX_YAML);
        Object loaded = new Yaml(new SafeConstructor(options)).load(new String(content, StandardCharsets.UTF_8));
        if (loaded == null) return null;
        if (!(loaded instanceof Map<?, ?> map)) throw new IllegalArgumentException("expected key: value pairs at the top level");
        return section(Map.of("root", map), "root");
    }

    private static String reason(RuntimeException e) {
        if (e instanceof org.yaml.snakeyaml.error.MarkedYAMLException marked && marked.getProblemMark() != null)
            return "line " + (marked.getProblemMark().getLine() + 1) + ": " + marked.getProblem();
        return String.valueOf(e.getMessage()).lines().findFirst().orElse("unreadable");
    }

    private static Set<String> materials() {
        try (var in = PackLinter.class.getResourceAsStream("/item-materials.txt")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().collect(Collectors.toUnmodifiableSet());
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}
