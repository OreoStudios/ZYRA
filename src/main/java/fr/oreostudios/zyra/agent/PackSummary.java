package fr.oreostudios.zyra.agent;

import fr.oreostudios.zyra.generation.PackSpec;
import java.util.*;

/** A specification in one readable line per definition. */
final class PackSummary {
    static String of(PackSpec spec) {
        List<String> lines = new ArrayList<>();
        for (var item : spec.items())
            lines.add(item.type() + " " + item.id() + " (" + item.name() + (item.type() == PackSpec.Type.item ? value(", ", item.material()) : "") + value(", damage ", item.damage())
                    + value(", slot ", item.slot()) + value(", armor ", item.armor()) + ")");
        for (var creature : spec.creatures())
            lines.add(creature.preset() + " " + creature.id() + " (" + creature.name() + value(", health ", creature.health())
                    + value(", damage ", creature.damage()) + (creature.model() == null ? "" : ", the uploaded model " + creature.model() + value(" at scale ", creature.scale())) + ")" + (creature.skills().isEmpty() ? "" : ", skills: " + String.join(", ",
                    creature.skills().stream().map(s -> s.id() + " = " + effect(s) + " " + when(s.trigger()) + value(", shown by animation ", s.animation())).toList())));
        for (var backpack : spec.backpacks()) lines.add("backpack " + backpack.id() + " (" + backpack.rows() + " rows of storage)");
        for (var menu : spec.menus())
            lines.add("menu " + menu.id() + " (" + menu.rows() + " rows, " + menu.buttons().size() + " buttons" + value(", command /", menu.command()) + ")");
        return "\n- " + String.join("\n- ", lines);
    }

    private static String effect(PackSpec.Skill skill) {
        var action = skill.action() == null ? PackSpec.Action.damage : skill.action();
        String amount = number(skill.amount() == null ? 1 : skill.amount());
        return switch (action) {
            case damage -> amount + " damage";
            case heal -> "heals itself by " + amount;
            case fire -> "sets on fire for " + amount + " seconds";
            case potion -> (skill.potion() == null ? PackSpec.Potion.poison : skill.potion()) + " for " + amount + " seconds";
            case lightning -> "lightning strike";
            case knockback -> "knocks back";
            case pull -> "pulls closer";
            case leap -> "leaps";
        };
    }

    private static String when(PackSpec.Trigger trigger) {
        return switch (trigger == null ? PackSpec.Trigger.attack : trigger) {
            case attack -> "when it attacks";
            case damaged -> "when it is hurt";
            case target -> "when it notices an enemy";
            case timer -> "every few seconds";
            case spawn -> "when it appears";
            case interact -> "when it is clicked";
            case death -> "when it dies";
        };
    }

    private static String number(double value) {
        return value == Math.rint(value) ? String.valueOf((long) value) : String.valueOf(value);
    }

    private static String value(String label, Object value) {
        return value == null ? "" : label + (value instanceof Double number ? number(number) : value);
    }

    private PackSummary() {}
}
