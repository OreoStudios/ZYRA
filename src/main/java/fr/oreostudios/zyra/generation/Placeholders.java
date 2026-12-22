package fr.oreostudios.zyra.generation;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.*;
import java.util.*;
import javax.imageio.ImageIO;
import com.fasterxml.jackson.databind.ObjectMapper;

/** Simple stand-in art, so a generated pack compiles and shows in game before real textures exist. */
final class Placeholders {
    enum Shape { TILE, GEM, SWORD }

    static byte[] icon(String color, Shape shape) {
        Color base = parse(color);
        var image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int along = x + (15 - y), across = Math.abs(x - (15 - y));
                boolean filled = switch (shape) {
                    case TILE -> true;
                    case GEM -> Math.abs(x * 2 - 15) + Math.abs(y * 2 - 15) <= 15;
                    case SWORD -> across <= 1 && along >= 2 && along <= 28 || along >= 8 && along <= 10 && across <= 6;
                };
                if (!filled) continue;
                boolean handle = shape == Shape.SWORD && along <= 10;
                boolean edge = shape == Shape.TILE && (x == 0 || y == 0 || x == 15 || y == 15);
                Color pixel = handle ? new Color(0x6b4a2b) : edge ? base.darker() : (x * 7 + y * 13) % 5 == 0 ? base.brighter() : base;
                image.setRGB(x, y, pixel.getRGB());
            }
        }
        return png(image);
    }

    static byte[] armorLayer(String color) {
        Color base = parse(color);
        var image = new BufferedImage(64, 32, BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < 32; y++)
            for (int x = 0; x < 64; x++) image.setRGB(x, y, ((x + y) % 6 == 0 ? base.darker() : base).getRGB());
        return png(image);
    }

    /** A small two-part Blockbench rig with idle and walk clips. */
    static byte[] model(String name, String color) {
        String texture = "data:image/png;base64," + Base64.getEncoder().encodeToString(icon(color, Shape.TILE));
        var model = new LinkedHashMap<String, Object>();
        model.put("meta", Map.of("format_version", "4.10", "model_format", "free", "box_uv", false));
        model.put("name", name);
        model.put("resolution", Map.of("width", 16, "height", 16));
        model.put("elements", List.of(cube("cube_body", List.of(-4, 0, -6), List.of(4, 8, 6)),
                cube("cube_head", List.of(-3, 6, -11), List.of(3, 12, -5))));
        model.put("outliner", List.of(Map.of("name", "body", "uuid", "body", "origin", List.of(0, 4, 0), "rotation", List.of(0, 0, 0),
                "children", List.of("cube_body", Map.of("name", "head", "uuid", "head", "origin", List.of(0, 8, -5),
                        "rotation", List.of(0, 0, 0), "children", List.of("cube_head"))))));
        model.put("textures", List.of(Map.of("name", name + ".png", "id", "0", "uuid", "texture", "source", texture)));
        model.put("animations", List.of(clip("idle", 2, 4), clip("walk", 1, 10)));
        try {
            return new ObjectMapper().writeValueAsBytes(model);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static Map<String, Object> cube(String id, List<Integer> from, List<Integer> to) {
        var faces = new LinkedHashMap<String, Object>();
        for (String side : List.of("north", "east", "south", "west", "up", "down"))
            faces.put(side, Map.of("uv", List.of(0, 0, 16, 16), "texture", 0));
        return Map.of("name", id, "uuid", id, "type", "cube", "from", from, "to", to, "origin", List.of(0, 0, 0), "faces", faces);
    }

    private static Map<String, Object> clip(String name, int seconds, int degrees) {
        List<Object> frames = new ArrayList<>();
        for (int i = 0; i <= 2; i++)
            frames.add(Map.of("channel", "rotation", "uuid", name + i, "time", i * seconds / 2.0, "interpolation", "linear",
                    "data_points", List.of(Map.of("x", String.valueOf(i == 1 ? degrees : 0), "y", "0", "z", "0"))));
        return Map.of("name", name, "uuid", "clip_" + name, "loop", "loop", "length", seconds, "snapping", 24,
                "animators", Map.of("head", Map.of("name", "head", "type", "bone", "keyframes", frames)));
    }

    private static Color parse(String color) {
        return color != null && color.matches("#[0-9a-fA-F]{6}") ? Color.decode(color) : new Color(0x9aa7b4);
    }

    private static byte[] png(BufferedImage image) {
        var output = new ByteArrayOutputStream();
        try {
            ImageIO.write(image, "png", output);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return output.toByteArray();
    }

    private Placeholders() {}
}
