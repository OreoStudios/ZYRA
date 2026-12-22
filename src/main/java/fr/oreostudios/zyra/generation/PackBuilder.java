package fr.oreostudios.zyra.generation;

import fr.oreostudios.zyra.assets.UploadedModel;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;
import org.yaml.snakeyaml.*;

/** Renders a {@link PackSpec} as a CustomiZer source pack in the compact format, then checks the result. */
public final class PackBuilder {
    public record Result(String id, byte[] zip, List<String> problems, List<String> placeholders) {
        public boolean valid() {
            return problems.isEmpty();
        }
    }

    private static final Set<PackSpec.Potion> HELPFUL = Set.of(PackSpec.Potion.regeneration, PackSpec.Potion.strength, PackSpec.Potion.speed, PackSpec.Potion.resistance);
    private static final String AXES = """
            # The model was saved with Blockbench 5. Delete this file if its animations bend the wrong way.
            animation-axes=blockbench
            """;

    private final PackLinter linter = new PackLinter();

    public Result build(PackSpec spec) {
        return build(spec, List.of());
    }

    /** @param models what the customer uploaded, creatures refer to them by file name */
    public Result build(PackSpec spec, List<UploadedModel> models) {
        Map<String, byte[]> files = new TreeMap<>();
        List<String> problems = new ArrayList<>(), placeholders = new ArrayList<>();
        String id = spec.id() == null ? "" : spec.id();
        if (!id.matches("[a-z0-9_]{1,48}")) problems.add("pack id must use only a-z, 0-9 and _");
        if (spec.items().isEmpty() && spec.creatures().isEmpty() && spec.backpacks().isEmpty() && spec.menus().isEmpty())
            problems.add("the pack is empty: add at least one item, creature, backpack or menu");
        if (spec.items().size() + spec.creatures().size() + spec.menus().size() + spec.backpacks().size() > 64)
            problems.add("a pack can hold at most 64 definitions");
        if (!problems.isEmpty()) return new Result(id, new byte[0], problems, List.of());

        var manifest = map("schema-version", 1, "id", id, "name", spec.name(), "version", "1.0.0", "description", spec.description());
        files.put("pack.yml", yaml(manifest));
        Set<String> backpackItems = new HashSet<>(), armorSets = new HashSet<>();
        var items = new ArrayList<>(spec.items());
        var backpacks = new ArrayList<PackSpec.Backpack>();
        for (var backpack : spec.backpacks()) {
            // Specifications tend to forget the backpack's own item, or to reuse the sword next to it.
            boolean weapon = items.stream().anyMatch(i -> i.id().equals(backpack.item()) && i.damage() != null);
            String item = weapon || backpack.item().isEmpty() ? backpack.id() : backpack.item();
            if (items.stream().noneMatch(i -> i.id().equals(item)))
                items.add(new PackSpec.Item(item, PackSpec.Type.item, backpack.name(), null, null, null, null, null, null, null, null));
            backpacks.add(new PackSpec.Backpack(backpack.id(), backpack.name(), item, backpack.rows()));
            backpackItems.add(item);
        }
        var armor = items.stream().filter(i -> i.type() == PackSpec.Type.armor).toList();
        // Pieces for different slots without a set belong together, so they share one pair of worn textures.
        String set = armor.stream().map(PackSpec.Item::slot).distinct().count() == armor.size() ? id : null;
        for (var item : items) item(item, set, backpackItems.contains(item.id()), armorSets, files, problems, placeholders);
        for (var creature : spec.creatures()) creature(creature, id, models, files, problems, placeholders);
        for (var backpack : backpacks)
            put(files, problems, "backpacks/" + backpack.id() + ".yml", yaml(map("id", backpack.id(), "type", "backpack",
                    "name", backpack.name(), "item", backpack.item(), "rows", backpack.rows())));
        for (var menu : spec.menus()) menu(menu, id, files, problems);
        problems.addAll(linter.check(files));
        return new Result(id, problems.isEmpty() ? zip(id, files) : new byte[0], List.copyOf(problems), List.copyOf(placeholders));
    }

    private static void item(PackSpec.Item item, String commonSet, boolean backpack, Set<String> armorSets, Map<String, byte[]> files,
                             List<String> problems, List<String> placeholders) {
        String type = (item.type() == null ? PackSpec.Type.item : item.type()).name();
        String material = item.material() == null ? item.damage() != null && type.equals("item") ? "DIAMOND_SWORD" : null : item.material().toUpperCase(Locale.ROOT).replace("MINECRAFT:", "");
        var out = map("id", item.id(), "type", type, "name", item.name());
        // A plain item without a colour keeps its vanilla look. Everything else needs a texture to compile.
        boolean textured = !type.equals("item") || backpack || item.color() != null;
        if (Set.of("item", "furniture", "wearable").contains(type)) out.put("material", material == null ? "PAPER" : material);
        if (textured) {
            String texture = item.id() + ".png";
            out.put("texture", texture);
            put(files, problems, "textures/" + texture, Placeholders.icon(item.color(), type.equals("block") ? Placeholders.Shape.TILE
                    : material != null && material.endsWith("_SWORD") ? Placeholders.Shape.SWORD : Placeholders.Shape.GEM));
            placeholders.add("textures/" + texture);
        }
        if (item.damage() != null && type.equals("item")) out.put("attributes", map("damage", item.damage()));
        if (item.slot() != null && Set.of("armor", "wearable").contains(type)) out.put("slot", item.slot().name());
        if (item.sitHeight() != null && type.equals("furniture")) out.put("sit_height", item.sitHeight());
        if (type.equals("armor")) {
            String set = item.armorSet() != null ? item.armorSet() : commonSet != null ? commonSet : item.id();
            out.put("armor_set", set);
            if (item.armor() != null) out.put("armor", item.armor());
            if (item.toughness() != null) out.put("toughness", item.toughness());
            if (armorSets.add(set)) {
                List<String> layers = List.of(set + "_layer_1.png", set + "_layer_2.png");
                out.put("layers", layers);
                for (String layer : layers) {
                    put(files, problems, "textures/" + layer, Placeholders.armorLayer(item.color()));
                    placeholders.add("textures/" + layer);
                }
            }
        }
        put(files, problems, "items/" + item.id() + ".yml", yaml(out));
    }

    private static void creature(PackSpec.Creature creature, String pack, List<UploadedModel> models, Map<String, byte[]> files, List<String> problems, List<String> placeholders) {
        var uploaded = models.stream().filter(m -> m.file().equals(creature.model())).findFirst().orElse(null);
        if (creature.model() != null && uploaded == null) problems.add(creature.id() + ": there is no uploaded model " + creature.model()
                + (models.isEmpty() ? ", leave model empty" : ", use one of " + models.stream().map(UploadedModel::file).toList()));
        String model = uploaded == null ? creature.id() + ".bbmodel" : pack + "_" + uploaded.file();
        // CustomiZer wants creature and model names to be unique across every installed pack, bundled ones included.
        if (uploaded != null && uploaded.file().equals(creature.id() + ".bbmodel"))
            problems.add(creature.id() + ": other packs may have a creature with this id, use a longer one such as " + creature.id() + "_" + (creature.preset() == null ? "pet" : creature.preset().name()));
        var states = new LinkedHashMap<String, Object>();
        var out = map("type", "entity", "id", creature.id(), "name", creature.name(), "model", model,
                "base-entity", uploaded != null || creature.baseEntity() == null ? "HUSK" : creature.baseEntity().toUpperCase(Locale.ROOT).replace("MINECRAFT:", ""),
                "preset", (creature.preset() == null ? PackSpec.Preset.companion : creature.preset()).name(),
                "health", creature.health(), "damage", creature.damage());
        var skills = new LinkedHashMap<String, Object>();
        for (var skill : creature.skills()) {
            var action = skill.action() == null ? PackSpec.Action.damage : skill.action();
            double amount = skill.amount() == null ? 1 : skill.amount();
            if (!Double.isFinite(amount) || amount < 0 || amount > 1000) problems.add(creature.id() + "." + skill.id() + ": amount must be 0 to 1000");
            var step = map("type", action.name());
            switch (action) {
                case damage, heal -> step.put("amount", amount);
                case fire -> step.put("ticks", (int) (amount * 20));
                case knockback, pull, leap -> step.put("strength", amount);
                case potion -> {
                    step.put("effect", (skill.potion() == null ? PackSpec.Potion.poison : skill.potion()).name());
                    step.put("duration", (int) (amount * 20));
                }
                case lightning -> { }
            }
            Integer cast = null;
            List<Object> actions = new ArrayList<>(List.of(step));
            if (uploaded != null && skill.animation() != null && !skill.animation().isBlank()) {
                var clip = uploaded.clip(skill.animation()).orElse(null);
                if (clip == null) problems.add(unknownClip(creature.id() + "." + skill.id(), skill.animation(), uploaded));
                else {
                    states.put("skill_" + skill.id(), map("name", clip.name(), "loop", false, "priority", 20));
                    actions.addFirst(map("type", "animation", "state", "skill_" + skill.id(), "target", "self"));
                    // No other skill cuts the movement short.
                    cast = (int) Math.clamp(Math.round(clip.seconds() * 20), 1, 60);
                    // The hit lands in the middle of the movement.
                    step.put("delay", (int) Math.min(60, Math.round(clip.seconds() * 10)));
                }
            }
            boolean self = action == PackSpec.Action.heal || action == PackSpec.Action.potion && skill.potion() != null && HELPFUL.contains(skill.potion());
            boolean timer = skill.trigger() == PackSpec.Trigger.timer;
            var definition = map("trigger", (skill.trigger() == null ? PackSpec.Trigger.attack : skill.trigger()).name(),
                    "cooldown", (int) Math.round((skill.cooldownSeconds() == null ? 5 : skill.cooldownSeconds()) * 20),
                    "target", self ? "self" : action == PackSpec.Action.leap ? null : "target",
                    "cast-ticks", cast, "conditions", uploaded == null || !timer ? null : !self ? map("target-within", 12)
                            : action == PackSpec.Action.heal ? map("health-below", 0.9) : null, "actions", actions);
            if (skills.put(String.valueOf(skill.id()), definition) != null) problems.add(creature.id() + ": duplicate skill " + skill.id());
        }
        if (!skills.isEmpty()) out.put("skills", skills);
        if (uploaded == null) {
            put(files, problems, "models/" + model, Placeholders.model(creature.id(), creature.color()));
            placeholders.add("models/" + model);
        } else {
            files.put("models/" + model, uploaded.content());
            if (uploaded.blockbench5()) files.put("models/" + model + ".properties", AXES.getBytes(StandardCharsets.UTF_8));
            out.put("advanced", advanced(creature, uploaded, states, problems));
        }
        put(files, problems, "entities/" + creature.id() + ".yml", yaml(out));
    }

    /** The settings that make an uploaded model move, sound and collide like itself instead of like its base mob. */
    private static Map<String, Object> advanced(PackSpec.Creature creature, UploadedModel model, Map<String, Object> states, List<String> problems) {
        var clips = model.detected();
        for (var chosen : creature.animations()) {
            if (chosen.event() == null || chosen.clip() == null) continue;
            if (model.clip(chosen.clip()).isEmpty()) problems.add(unknownClip(creature.id(), chosen.clip(), model));
            else clips.put(chosen.event(), chosen.clip());
        }
        var triggers = new LinkedHashMap<String, Object>();
        clips.forEach((event, clip) -> {
            states.put(event.name(), map("name", clip, "loop", event.loops));
            triggers.put(event.trigger, event.name());
        });
        double scale = creature.scale() == null ? 1 : creature.scale();
        if (!Double.isFinite(scale) || scale < 0.05 || scale > 16) problems.add(creature.id() + ": scale must be 0.05 to 16");
        // An uploaded model always moves as a husk, which is 1.95 blocks tall and brings no attacks of its own.
        double hitbox = Math.round(Math.clamp(model.height() * scale / 1.95, 0.25, 6) * 100) / 100.0;
        return map("model", map("scale", scale), "attributes", model.height() > 0 ? map("hitbox-scale", hitbox) : null,
                "silent", true, "vanilla-drops", false, "animations", states.isEmpty() ? null : states, "triggers", triggers.isEmpty() ? null : triggers);
    }

    private static String unknownClip(String at, String clip, UploadedModel model) {
        return at + ": the model has no animation " + clip + ", its animations are " + String.join(", ", model.clips().stream().limit(200).map(UploadedModel.Clip::name).toList());
    }

    private static void menu(PackSpec.Menu menu, String pack, Map<String, byte[]> files, List<String> problems) {
        var out = map("id", menu.id(), "type", "menu", "title", menu.title(), "rows", menu.rows());
        if (menu.command() != null && !menu.command().isBlank()) out.put("commands", List.of(menu.command().replaceFirst("^/", "").toLowerCase(Locale.ROOT)));
        var buttons = new LinkedHashMap<String, Object>();
        for (var button : menu.buttons()) {
            String item = button.item() == null || button.item().matches("(?i)\\s*|(minecraft:)?air") ? "PAPER"
                    : button.item().replaceFirst("(?i)^minecraft:", "");
            boolean own = files.containsKey("textures/" + PackSpec.cleanId(item) + ".png");
            // A pack item without its own texture is not in the visual registry, so show its material instead.
            buttons.put("button_" + buttons.size(), map("slot", button.slot(), "item", own ? pack + ":" + PackSpec.cleanId(item) : item.toUpperCase(Locale.ROOT),
                    "name", button.name(), "lore", button.lore().isEmpty() ? null : button.lore(), "click", button.click().stream().map(PackBuilder::click).toList()));
        }
        out.put("buttons", buttons);
        put(files, problems, "menus/" + menu.id() + ".yml", yaml(out));
    }

    private static String click(PackSpec.Click click) {
        var effect = click.effect() == null ? PackSpec.Effect.close : click.effect();
        String value = click.value() == null ? "" : click.value().strip();
        return switch (effect) {
            case close -> "close";
            case open_menu -> "open_menu:" + PackSpec.cleanId(value);
            case player_command, console_command -> effect + ":" + value.replaceFirst("^/", "");
            case message, sound -> effect + ":" + value;
        };
    }

    private static void put(Map<String, byte[]> files, List<String> problems, String path, byte[] content) {
        if (files.putIfAbsent(path, content) != null) problems.add("duplicate id: " + path + " is defined twice");
    }

    /** Absent values are left out so CustomiZer applies its own defaults. */
    private static Map<String, Object> map(Object... entries) {
        var result = new LinkedHashMap<String, Object>();
        for (int i = 0; i < entries.length; i += 2) if (entries[i + 1] != null) result.put((String) entries[i], entries[i + 1]);
        return result;
    }

    private static byte[] yaml(Map<String, Object> content) {
        var options = new DumperOptions();
        options.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
        options.setWidth(200);
        return new Yaml(options).dump(content).getBytes(StandardCharsets.UTF_8);
    }

    private static byte[] zip(String folder, Map<String, byte[]> files) {
        var output = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(output, StandardCharsets.UTF_8)) {
            for (var file : files.entrySet()) {
                var entry = new ZipEntry(folder + "/" + file.getKey());
                // Fixed, so the same specification gives the same bytes. ZIP cannot store dates before 1980.
                entry.setTimeLocal(java.time.LocalDateTime.of(2000, 1, 1, 0, 0));
                zip.putNextEntry(entry);
                zip.write(file.getValue());
                zip.closeEntry();
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return output.toByteArray();
    }
}
