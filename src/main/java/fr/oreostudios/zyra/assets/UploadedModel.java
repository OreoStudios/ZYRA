package fr.oreostudios.zyra.assets;

import java.io.*;
import java.util.*;
import java.util.regex.Pattern;

/**
 * A Blockbench model somebody sent, and what its animations are for.
 *
 * @param file   a name CustomiZer accepts, for example venusaur.bbmodel
 * @param height in blocks, at scale 1
 */
public record UploadedModel(String file, byte[] content, List<Clip> clips, int bones, double height, boolean blockbench5) {
    /** What a creature does by itself, with the trigger CustomiZer calls it by. */
    public enum Event {
        idle("ON_STOP", true, "idle", "standing", "rest", "breathe", "hover"),
        walk("ON_MOVE", true, "walk", "walking", "move", "moving", "fly", "flying", "swim"),
        run("ON_RUN", true, "run", "running", "sprint"),
        jump("ON_JUMP", false, "jump", "jumping"),
        attack("ON_ATTACK", false, "attack", "melee", "bite", "strike", "slash"),
        hurt("ON_DAMAGE", false, "hurt", "damage", "damaged", "hit"),
        death("ON_DEATH", false, "death", "die", "dying", "dead", "faint"),
        spawn("ON_SPAWN", false, "spawn", "summon", "appear"),
        despawn("ON_DESPAWN", false, "despawn", "vanish", "disappear"),
        interact("ON_INTERACT", false, "interact", "greet", "pet", "wave"),
        target_found("ON_TARGET_ACQUIRED", false, "targetacquired", "battlestart", "alert"),
        target_lost("ON_TARGET_LOST", false, "targetlost", "battleend");

        public final String trigger;
        public final boolean loops;
        private final List<String> words;

        Event(String trigger, boolean loops, String... words) {
            this.trigger = trigger;
            this.loops = loops;
            this.words = List.of(words);
        }
    }

    public record Clip(String name, double seconds, boolean loops) {}

    private static final Pattern NAME = Pattern.compile("[\\w .:-]{1,64}");
    /** Clips that lead into or out of another one: sprint_start is no running animation. */
    private static final Set<String> PARTS = Set.of("start", "stop", "end", "intro", "outro");

    /** @throws IOException with a message for the user */
    public static UploadedModel read(String name, byte[] content) throws IOException {
        BlockbenchAnalyzer.Model model;
        try {
            model = new BlockbenchAnalyzer().analyze(new ByteArrayInputStream(content));
        } catch (IOException e) {
            throw new IOException("I could not read " + file(name) + ". Please save it again in Blockbench with File > Save Project and send that .bbmodel file.");
        }
        if (model.geometry().isEmpty()) throw new IOException("The model " + file(name) + " is empty: it contains no cubes or meshes.");
        // Names end up in prompts, so only ordinary ones are used.
        var clips = model.animations().stream().filter(a -> NAME.matcher(a.name()).matches())
                .map(a -> new Clip(a.name(), a.seconds(), "loop".equals(a.loop()))).toList();
        return new UploadedModel(file(name), content, clips, model.groups().size(), model.height(), model.formatVersion().matches("5(\\.\\d+)*"));
    }

    private static String file(String name) {
        String stem = name.replaceFirst("(?i)\\.bbmodel$", "").toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_|_$", "");
        return (stem.isEmpty() ? "model" : stem.substring(0, Math.min(48, stem.length()))) + ".bbmodel";
    }

    public Optional<Clip> clip(String name) {
        return clips.stream().filter(c -> c.name().equals(name)).findFirst();
    }

    /** The clip for each event, by its name: "walk", "animation.dragon.walk" and "DragonWalk" all walk. */
    public Map<Event, String> detected() {
        var result = new EnumMap<Event, String>(Event.class);
        for (var event : Event.values()) {
            find(event, true).or(() -> find(event, false)).ifPresent(clip -> result.put(event, clip));
        }
        return result;
    }

    private Optional<String> find(Event event, boolean whole) {
        for (String word : event.words) {
            for (var clip : clips) {
                String last = clip.name().substring(clip.name().lastIndexOf('.') + 1);
                var parts = Arrays.asList(last.replaceAll("([a-z])([A-Z])", "$1_$2").toLowerCase(Locale.ROOT).split("[^a-z]+"));
                if (whole ? String.join("", parts).equals(word) : parts.contains(word) && Collections.disjoint(parts, PARTS)) return Optional.of(clip.name());
            }
        }
        return Optional.empty();
    }

    /** For the language model. The file itself never goes there. */
    public String describe() {
        var text = new StringBuilder(file).append(": ").append(String.format(Locale.ROOT, "%.1f", height)).append(" blocks tall, ").append(bones).append(" bones, ");
        if (clips.isEmpty()) return text.append("no animations").toString();
        text.append(clips.size()).append(" animations: ").append(String.join(", ", clips.stream().limit(200).map(Clip::name).toList()));
        return text.append("\n  used by themselves: ").append(String.join(", ", detected().entrySet().stream().map(e -> e.getKey() + " = " + e.getValue()).toList())).toString();
    }
}
