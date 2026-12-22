package fr.oreostudios.zyra.generation;

import fr.oreostudios.zyra.assets.UploadedModel;
import java.text.Normalizer;
import java.util.*;
import org.springframework.ai.tool.annotation.ToolParam;

/**
 * What the model fills in. It never writes YAML: {@link PackBuilder} turns this into files, so
 * indentation, invented keys and wrong folders cannot happen. The JSON schema of this record constrains
 * the model's output, which is why closed lists are enums, spelled the way CustomiZer spells them.
 */
public record PackSpec(
        @ToolParam(description = "Pack id: a-z, 0-9 and _ only, for example frost_pack") String id,
        @ToolParam(description = "Pack display name") String name,
        @ToolParam(required = false, description = "One sentence about the pack") String description,
        @ToolParam(required = false, description = "Items, swords, blocks, furniture, armor pieces and cosmetics") List<Item> items,
        @ToolParam(required = false, description = "Creatures: companions, bosses, hostile mobs, npcs") List<Creature> creatures,
        @ToolParam(required = false, description = "Only when the user asks for a backpack. Each one uses its own item of this pack") List<Backpack> backpacks,
        @ToolParam(required = false, description = "Only when the user asks for a menu") List<Menu> menus) {

    public PackSpec {
        id = cleanId(id);
        items = copy(items);
        creatures = copy(creatures);
        backpacks = copy(backpacks);
        menus = copy(menus);
    }

    public enum Type { item, block, furniture, armor, wearable }
    public enum Slot { head, chest, legs, feet, hat, back, offhand }
    public enum Preset { companion, hostile, passive, boss, npc }
    public enum Trigger { attack, damaged, target, timer, spawn, interact, death }
    public enum Action { damage, heal, fire, lightning, knockback, pull, leap, potion }
    public enum Potion { poison, wither, slowness, weakness, blindness, regeneration, strength, speed, resistance }

    public record Item(
            @ToolParam(description = "Item id: a-z, 0-9 and _ only") String id,
            @ToolParam(description = "Swords, tools and plain items are type item") Type type,
            @ToolParam(description = "Display name, MiniMessage colours allowed, for example <red>Fire Sword") String name,
            @ToolParam(required = false, description = "Minecraft material for item, furniture and wearable, for example DIAMOND_SWORD, STICK or PAPER") String material,
            @ToolParam(required = false, description = "Main colour as #rrggbb, used for the placeholder texture") String color,
            @ToolParam(required = false, description = "Attack damage, swords only") Double damage,
            @ToolParam(required = false, description = "armor: head, chest, legs or feet. wearable: hat, back or offhand") Slot slot,
            @ToolParam(required = false, description = "armor only: id shared by all pieces of one set, for example ruby") String armorSet,
            @ToolParam(required = false, description = "armor only: armor points 0 to 30") Double armor,
            @ToolParam(required = false, description = "armor only: toughness 0 to 30") Double toughness,
            @ToolParam(required = false, description = "furniture only: seat height 0 to 3 blocks, only when players can sit on it") Double sitHeight) {
        public Item {
            id = cleanId(id);
            armorSet = armorSet == null || armorSet.isBlank() ? null : cleanId(armorSet);
        }
    }

    public record Creature(
            @ToolParam(description = "Creature id: a-z, 0-9 and _ only") String id,
            @ToolParam(description = "Display name, MiniMessage colours allowed") String name,
            @ToolParam(description = "companion follows and protects its owner") Preset preset,
            @ToolParam(required = false, description = "Minecraft mob it is based on, for example HUSK or WOLF") String baseEntity,
            @ToolParam(required = false, description = "Main colour as #rrggbb, used for the placeholder model") String color,
            @ToolParam(required = false, description = "Health points") Double health,
            @ToolParam(required = false, description = "Attack damage") Double damage,
            @ToolParam(required = false, description = "Abilities") List<Skill> skills,
            @ToolParam(required = false, description = "File name from MODELS when the creature uses an uploaded model, for example dragon.bbmodel") String model,
            @ToolParam(required = false, description = "Size of the uploaded model, 1 is the size it was drawn in") Double scale,
            @ToolParam(required = false, description = "Only to change which clip of the uploaded model an event uses. The usual ones are found by name") List<Playback> animations) {
        public Creature {
            id = cleanId(id);
            skills = copy(skills);
            model = model == null || model.isBlank() ? null : model.strip();
            animations = copy(animations);
        }
    }

    public record Playback(
            @ToolParam(description = "What happens") UploadedModel.Event event,
            @ToolParam(description = "Exact clip name of the uploaded model") String clip) {}

    public record Skill(
            @ToolParam(description = "Skill id: a-z, 0-9 and _ only") String id,
            @ToolParam(description = "When it fires. damaged: when it is hurt, target: when it notices an enemy") Trigger trigger,
            @ToolParam(description = "What it does") Action action,
            @ToolParam(required = false, description = "Damage or health points, seconds of fire or potion, or strength of knockback, pull and leap") Double amount,
            @ToolParam(required = false, description = "Cooldown in seconds") Double cooldownSeconds,
            @ToolParam(required = false, description = "potion only: the effect") Potion potion,
            @ToolParam(required = false, description = "Exact clip name of the uploaded model that shows this skill") String animation) {
        public Skill {
            id = cleanId(id);
        }
    }

    public record Backpack(
            @ToolParam(description = "Backpack id: a-z, 0-9 and _ only") String id,
            @ToolParam(description = "Display name") String name,
            @ToolParam(description = "Id of a type item entry of this pack") String item,
            @ToolParam(description = "Storage rows, 1 to 6") Integer rows) {
        public Backpack {
            id = cleanId(id);
            item = cleanId(item == null ? "" : item.substring(item.indexOf(':') + 1));
        }
    }

    public record Menu(
            @ToolParam(description = "Menu id: a-z, 0-9 and _ only") String id,
            @ToolParam(description = "Menu title") String title,
            @ToolParam(description = "Rows, 1 to 6") Integer rows,
            @ToolParam(required = false, description = "Command that opens it, without /") String command,
            @ToolParam(description = "Buttons") List<Button> buttons) {
        public Menu {
            id = cleanId(id);
            buttons = copy(buttons);
        }
    }

    public enum Effect { close, message, open_menu, sound, player_command, console_command }

    public record Click(
            @ToolParam(description = "Kind of action") Effect effect,
            @ToolParam(required = false, description = "The message text, menu id, sound key or command without /. Empty for close") String value) {}

    public record Button(
            @ToolParam(description = "Slot, 0 is the top left, 9 slots per row") Integer slot,
            @ToolParam(description = "Minecraft material such as DIAMOND, or the id of a textured item of this pack. Never AIR") String item,
            @ToolParam(description = "Button name") String name,
            @ToolParam(required = false, description = "Lore lines") List<String> lore,
            @ToolParam(description = "What a click does") List<Click> click) {
        public Button {
            lore = copy(lore);
            click = copy(click);
        }
    }

    /** Models translate ids along with names. "Épée de Glace" becomes epee_de_glace, everywhere the same way. */
    static String cleanId(String value) {
        return value == null ? "" : Normalizer.normalize(value, Normalizer.Form.NFD).replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_|_$", "");
    }

    private static <T> List<T> copy(List<T> list) {
        return list == null ? List.of() : list.stream().filter(Objects::nonNull).toList();
    }
}
