package fr.oreostudios.zyra.generation;

import fr.oreostudios.zyra.assets.UploadedModel;
import fr.oreostudios.zyra.generation.PackSpec.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import static org.junit.jupiter.api.Assertions.*;

class PackBuilderTest {
    /** One of everything the agent can build. */
    static final PackSpec COMPLETE = new PackSpec("frost_pack", "Frost: the \"pack\"", "Ice things", List.of(
            new Item("frost_sword", Type.item, "<aqua>Frost Sword", "diamond_sword", "#66ccff", 12d, null, null, null, null, null),
            new Item("plain_gem", Type.item, "Gem", "minecraft:emerald", null, null, null, null, null, null, null),
            new Item("satchel", Type.item, "Satchel", "PAPER", null, null, null, null, null, null, null),
            new Item("ice_block", Type.block, "Ice Block", null, "#aaddff", null, null, null, null, null, null),
            new Item("ice_stool", Type.furniture, "Stool", null, "#88bbdd", null, null, null, null, null, 0.5),
            new Item("frost_helm", Type.armor, "Helm", null, "#66ccff", 5d, Slot.head, "frost", 3d, 2d, 1d),
            new Item("frost_boots", Type.armor, "Boots", null, "#66ccff", null, Slot.feet, "frost", 2d, null, null),
            new Item("ice_crown", Type.wearable, "Crown", null, "#ffffff", null, Slot.hat, null, null, null, null)),
            List.of(new Creature("frost_dragon", "<aqua>Dragon", Preset.companion, "WOLF", "#66ccff", 60d, 8d, List.of(
                    new Skill("bite", Trigger.attack, Action.damage, 4d, 3d, null, null), new Skill("mend", Trigger.damaged, Action.heal, 5d, 10d, null, null),
                    new Skill("burn", Trigger.attack, Action.fire, 3d, 8d, null, null), new Skill("storm", Trigger.timer, Action.lightning, null, 20d, null, null),
                    new Skill("shove", Trigger.attack, Action.knockback, 1.5, 6d, null, null), new Skill("grab", Trigger.target, Action.pull, 1d, 9d, null, null),
                    new Skill("pounce", Trigger.target, Action.leap, 1.2, 7d, null, null)), null, null, null)),
            List.of(new Backpack("travel", "Travel", "satchel", 4)),
            List.of(new Menu("frost_menu", "Frost", 1, "/frost", List.of(
                    new Button(0, "frost_sword", "Sword", List.of("Cold"), List.of(new Click(Effect.message, "<aqua>Brr"), new Click(Effect.open_menu, "Frost Menu"), new Click(Effect.player_command, "/spawn"))),
                    new Button(8, "minecraft:air", "Close", null, List.of(new Click(Effect.close, null)))))));

    private final PackBuilder builder = new PackBuilder();
    private final PackLinter linter = new PackLinter();

    private static byte[] zip(Map<String, String> files) throws IOException {
        var output = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(output)) {
            for (var file : files.entrySet()) {
                zip.putNextEntry(new ZipEntry(file.getKey()));
                zip.write(file.getValue().getBytes(StandardCharsets.UTF_8));
            }
        }
        return output.toByteArray();
    }

    private void assertProblem(String expected, List<String> problems) {
        assertTrue(problems.stream().anyMatch(p -> p.contains(expected)), expected + " not in " + problems);
    }

    @Test void buildsEveryFamilyAndTheArchivePassesTheLinter() {
        var result = builder.build(COMPLETE);
        assertEquals(List.of(), result.problems());
        assertEquals(List.of(), linter.check(result.zip()));
        assertArrayEquals(result.zip(), builder.build(COMPLETE).zip());
        assertTrue(result.placeholders().contains("models/frost_dragon.bbmodel"));
        assertFalse(result.placeholders().contains("textures/plain_gem.png"));
    }

    /** Hands the pack to CustomiZer's own validator, see docs/packs.md. */
    @Test @EnabledIfEnvironmentVariable(named = "ZYRA_EXPORT_PACK", matches = ".+")
    void exportsForTheRealValidator() throws Exception {
        Files.write(Path.of(System.getenv("ZYRA_EXPORT_PACK")), builder.build(COMPLETE).zip());
    }

    @Test void cleansIdsAndAddsTheForgottenBackpackItem() {
        var sword = new Item("Épée_Glace", Type.item, "Épée", "IRON_SWORD", "#00ffff", 9d, null, null, null, null, null);
        var backpack = new Backpack("sac-à-dos", "Sac", "minecraft:Sac Item", 3);
        var reused = new Backpack("autre", "Autre", "épée glace", 1);
        var menu = new Menu("glace", "Glace", 1, "/glace", List.of(new Button(0, "épée_glace", "Épée", null, List.of(new Click(Effect.close, "")))));
        var result = builder.build(new PackSpec("Pack de Glace!", "Glace", null, List.of(sword), null, List.of(backpack, reused), List.of(menu)));
        assertEquals(List.of(), result.problems());
        assertEquals("pack_de_glace", result.id());
        assertEquals(List.of("textures/epee_glace.png", "textures/sac_item.png", "textures/autre.png"), result.placeholders());
    }

    @Test void explainsWhatTheModelGotWrong() {
        assertProblem("empty", builder.build(new PackSpec("a", "A", null, null, null, null, null)).problems());
        assertProblem("pack id", builder.build(new PackSpec("../", "A", null, COMPLETE.items(), null, null, null)).problems());
        var item = new Item("x", Type.item, "X", "FIRE_SWORD", null, null, null, null, null, null, null);
        assertProblem("FIRE_SWORD is not a Minecraft item material, for example use DIAMOND_SWORD", builder.build(new PackSpec("a", "A", null, List.of(item), null, null, null)).problems());
        var twice = new Item("x", Type.item, "X", "STICK", null, null, null, null, null, null, null);
        assertProblem("defined twice", builder.build(new PackSpec("a", "A", null, List.of(twice, twice), null, null, null)).problems());
        var stick = new Item("x", Type.item, "X", "STICK", null, 5d, null, null, null, null, null);
        assertProblem("only on swords", builder.build(new PackSpec("a", "A", null, List.of(stick), null, null, null)).problems());
        var mob = new Creature("m", "M", Preset.hostile, "UNICORN", null, null, null, List.of(new Skill("s", Trigger.attack, Action.damage, -1d, 1d, null, null)), null, null, null);
        var problems = builder.build(new PackSpec("a", "A", null, null, List.of(mob), null, null)).problems();
        for (String expected : List.of("amount must be 0 to 1000", "UNICORN is not a Minecraft mob")) assertProblem(expected, problems);
        var menu = new Menu("m", "M", 1, null, List.of(new Button(9, "STONE", "A", null, List.of())));
        problems = builder.build(new PackSpec("a", "A", null, null, null, null, List.of(menu))).problems();
        assertProblem("slot 9 is outside a 9-slot menu", problems);
    }

    @Test void checksUploadedPacks() throws Exception {
        assertEquals(List.of(), linter.check(zip(Map.of("my/pack.yml", "schema-version: 1\nid: my", "my/items/a.yml", "id: a\nmaterial: STICK"))));
        assertProblem("pack.yml is missing", linter.check(zip(Map.of("items/a.yml", "id: a"))));
        assertProblem("textures/a.png does not exist", linter.check(zip(Map.of("pack.yml", "schema-version: 1\nid: my", "items/a.yml", "id: a\ntexture: a.png"))));
        assertProblem("invalid YAML, line 2", linter.check(zip(Map.of("pack.yml", "schema-version: 1\nid: [", "a.yml", "a: 1"))));
        assertProblem("invalid YAML", linter.check(zip(Map.of("pack.yml", "id: a\nid: b"))));
        assertProblem("invalid YAML", linter.check(zip(Map.of("pack.yml", "!!javax.script.ScriptEngineManager [x]"))));
        assertProblem("unsafe path", linter.check(zip(Map.of("../pack.yml", "id: a"))));
        assertProblem("not a readable ZIP", linter.check("nope".getBytes()));
        assertProblem("unknown action explode", linter.check(zip(Map.of("pack.yml", "schema-version: 1\nid: my",
                "menus/m.yml", "id: m\ntype: menu\ntitle: M\nrows: 1\nbuttons: {a: {slot: 0, item: STONE, name: A, click: [explode]}}"))));
        // Historical packs are laid out differently and must not raise false alarms.
        assertEquals(List.of(), linter.check(zip(Map.of("pack.yml", "schema-version: 1\nid: old\ncompatibility: {legacy-order: true}", "items/a.yml", "whatever: 1"))));
    }

    /** A walking creature as Blockbench saves it. */
    static UploadedModel model(String version, String... clips) throws IOException {
        String animations = String.join(",", Arrays.stream(clips).map(c -> "{\"name\":\"" + c + "\",\"length\":1,\"loop\":\"once\"}").toList());
        return UploadedModel.read("My Dragon!.bbmodel", ("{\"meta\":{\"format_version\":\"" + version + "\"},\"elements\":[{\"uuid\":\"a\",\"from\":[0,0,0],\"to\":[8,39,8]}],"
                + "\"animations\":[" + animations + "]}").getBytes(StandardCharsets.UTF_8));
    }

    private static String entry(byte[] zip, String name) throws IOException {
        try (var in = new ZipInputStream(new ByteArrayInputStream(zip))) {
            for (ZipEntry entry; (entry = in.getNextEntry()) != null; ) if (entry.getName().equals(name)) return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        return null;
    }

    @Test @SuppressWarnings("unchecked") void animatesAnUploadedModel() throws Exception {
        var model = model("5.0", "animation.dragon.idle", "sprint_start", "Dragon_Walk", "die", "fire_breath", "roar");
        assertEquals("my_dragon.bbmodel", model.file());
        assertEquals(Map.of(UploadedModel.Event.idle, "animation.dragon.idle", UploadedModel.Event.walk, "Dragon_Walk", UploadedModel.Event.death, "die"), model.detected());
        var breath = new Skill("breath", Trigger.timer, Action.fire, 3d, 8d, null, "fire_breath");
        var heal = new Skill("calm", Trigger.damaged, Action.potion, 5d, 8d, Potion.regeneration, null);
        var dragon = new Creature("dragon", "Dragon", Preset.boss, "RAVAGER", null, 200d, 9d, List.of(breath, heal), "my_dragon.bbmodel", 2d,
                List.of(new Playback(UploadedModel.Event.spawn, "roar")));
        var result = builder.build(new PackSpec("d", "D", null, null, List.of(dragon), null, null), List.of(model));
        assertEquals(List.of(), result.problems());
        assertEquals(List.of(), result.placeholders());
        assertEquals(new String(model.content()), entry(result.zip(), "d/models/d_my_dragon.bbmodel"));
        assertTrue(entry(result.zip(), "d/models/d_my_dragon.bbmodel.properties").contains("animation-axes=blockbench"));
        Map<String, Object> yaml = new org.yaml.snakeyaml.Yaml().load(entry(result.zip(), "d/entities/dragon.yml"));
        assertEquals("HUSK", yaml.get("base-entity"));
        var advanced = (Map<String, Object>) yaml.get("advanced");
        assertEquals(Map.of("ON_STOP", "idle", "ON_MOVE", "walk", "ON_DEATH", "death", "ON_SPAWN", "spawn"), advanced.get("triggers"));
        assertEquals(Map.of("hitbox-scale", 2.5), advanced.get("attributes"));
        var animations = (Map<String, Map<String, Object>>) advanced.get("animations");
        assertEquals(Map.of("name", "Dragon_Walk", "loop", true), animations.get("walk"));
        assertEquals(false, animations.get("death").get("loop"));
        var skills = (Map<String, Map<String, Object>>) yaml.get("skills");
        assertEquals(List.of(Map.of("type", "animation", "state", "skill_breath", "target", "self"), Map.of("type", "fire", "ticks", 60, "delay", 10)), skills.get("breath").get("actions"));
        assertEquals("self", skills.get("calm").get("target"));

        assertNull(entry(builder.build(new PackSpec("d", "D", null, null, List.of(dragon), null, null), List.of(model("4.10", "fire_breath", "roar"))).zip(), "d/models/d_my_dragon.bbmodel.properties"));
        assertProblem("no animation fire_breath, its animations are roar", builder.build(new PackSpec("d", "D", null, null, List.of(dragon), null, null), List.of(model("5.0", "roar"))).problems());
        var plain = new Creature("my_dragon", "Dragon", Preset.boss, null, null, 200d, 9d, null, "my_dragon.bbmodel", null, null);
        assertProblem("such as my_dragon_boss", builder.build(new PackSpec("d", "D", null, null, List.of(plain), null, null), List.of(model)).problems());
        assertProblem("there is no uploaded model", builder.build(new PackSpec("d", "D", null, null, List.of(dragon), null, null)).problems());
    }

    @Test void keepsUploadedModelsApartAndExplainsBrokenOnes(@org.junit.jupiter.api.io.TempDir Path folder) throws Exception {
        var store = new ModelStore(folder);
        UUID owner = UUID.randomUUID(), id = store.save(owner, model("5.0", "idle"));
        assertEquals("idle", store.load(owner, id, "x.bbmodel").orElseThrow().clips().getFirst().name());
        assertTrue(store.load(UUID.randomUUID(), id, "x.bbmodel").isEmpty());
        for (int i = 0; i < 10; i++) store.save(owner, model("5.0"));
        try (var files = Files.list(folder.resolve(owner.toString()))) { assertEquals(10, files.count()); }
        assertTrue(assertThrows(IOException.class, () -> UploadedModel.read("a.bbmodel", "nope".getBytes())).getMessage().contains("save it again in Blockbench"));
        assertTrue(assertThrows(IOException.class, () -> UploadedModel.read("a.bbmodel", "{\"meta\":{}}".getBytes())).getMessage().contains("empty"));
    }
}
