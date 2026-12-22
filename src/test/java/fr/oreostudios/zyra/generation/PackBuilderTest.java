package fr.oreostudios.zyra.generation;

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
                    new Skill("bite", Trigger.attack, Action.damage, 4d, 3d), new Skill("mend", Trigger.damaged, Action.heal, 5d, 10d),
                    new Skill("burn", Trigger.attack, Action.fire, 3d, 8d), new Skill("storm", Trigger.timer, Action.lightning, null, 20d),
                    new Skill("shove", Trigger.attack, Action.knockback, 1.5, 6d), new Skill("grab", Trigger.target, Action.pull, 1d, 9d),
                    new Skill("pounce", Trigger.target, Action.leap, 1.2, 7d)))),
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
        var mob = new Creature("m", "M", Preset.hostile, "UNICORN", null, null, null, List.of(new Skill("s", Trigger.attack, Action.damage, -1d, 1d)));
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
}
