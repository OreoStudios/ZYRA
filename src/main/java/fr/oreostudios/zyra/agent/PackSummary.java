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
                    + value(", damage ", creature.damage()) + ")" + (creature.skills().isEmpty() ? "" : ", skills: " + String.join(", ",
                    creature.skills().stream().map(s -> s.id() + " = " + s.action() + value(" ", s.amount()) + " on " + s.trigger()).toList())));
        for (var backpack : spec.backpacks()) lines.add("backpack " + backpack.id() + " (" + backpack.rows() + " rows of storage)");
        for (var menu : spec.menus())
            lines.add("menu " + menu.id() + " (" + menu.rows() + " rows, " + menu.buttons().size() + " buttons" + value(", command /", menu.command()) + ")");
        return "\n- " + String.join("\n- ", lines);
    }

    private static String value(String label, Object value) {
        return value == null ? "" : label + value;
    }

    private PackSummary() {}
}
