package fr.oreostudios.zyra.assets;

import com.fasterxml.jackson.core.*;
import com.fasterxml.jackson.databind.*;
import java.io.*;
import java.util.*;

public final class BlockbenchAnalyzer {
    private static final int MAX_BYTES = 25 * 1024 * 1024;
    private static final int MAX_ENTRIES = 20000;
    private final ObjectMapper mapper = new ObjectMapper(JsonFactory.builder()
            .streamReadConstraints(StreamReadConstraints.builder()
                    .maxNestingDepth(100).maxStringLength(MAX_BYTES).build()).build())
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);

    public record Animation(String name, String uuid, double seconds, String loop) {}
    public record Texture(String name, String uuid, String id) {}
    public record Group(String name, String uuid, String parentUuid) {}
    public record Geometry(String name, String uuid, String type) {}
    public record Model(String name, String format, int width, int height,
                        List<Group> groups, List<Geometry> geometry,
                        List<Animation> animations, List<Texture> textures) {}

    public Model analyze(InputStream input) throws IOException {
        byte[] bytes = input.readNBytes(MAX_BYTES + 1);
        if (bytes.length > MAX_BYTES) throw new IOException("Model too large");
        JsonNode root = mapper.readTree(bytes);
        if (root == null || !root.isObject() || !root.path("meta").isObject())
            throw new IOException("Invalid Blockbench model");
        List<Group> groups = new ArrayList<>();
        collectGroups(root.path("outliner"), "", groups);
        List<Geometry> geometry = new ArrayList<>();
        for (JsonNode node : entries(root.path("elements")))
            geometry.add(new Geometry(text(node,"name"), text(node,"uuid"), text(node,"type")));
        List<Animation> animations = new ArrayList<>();
        for (JsonNode node : entries(root.path("animations"))) {
            double length = node.path("length").asDouble(0);
            if (!Double.isFinite(length) || length < 0) throw new IOException("Invalid animation length");
            animations.add(new Animation(text(node,"name"), text(node,"uuid"), length, text(node,"loop")));
        }
        List<Texture> textures = new ArrayList<>();
        for (JsonNode node : entries(root.path("textures")))
            textures.add(new Texture(text(node,"name"), text(node,"uuid"), text(node,"id")));
        return new Model(text(root,"name"), text(root.path("meta"),"model_format"),
                root.path("resolution").path("width").asInt(),
                root.path("resolution").path("height").asInt(),
                List.copyOf(groups), List.copyOf(geometry), List.copyOf(animations), List.copyOf(textures));
    }

    private void collectGroups(JsonNode nodes, String parent, List<Group> groups) throws IOException {
        for (JsonNode node : entries(nodes)) {
            if (node.isTextual()) continue;
            if (!node.isObject() || groups.size() >= MAX_ENTRIES) throw new IOException("Invalid outliner");
            String uuid = text(node,"uuid");
            groups.add(new Group(text(node,"name"), uuid, parent));
            collectGroups(node.path("children"), uuid, groups);
        }
    }

    private Iterable<JsonNode> entries(JsonNode node) throws IOException {
        if (node.isMissingNode() || node.isNull()) return List.of();
        if (!node.isArray() || node.size() > MAX_ENTRIES) throw new IOException("Invalid model array");
        return node;
    }

    private String text(JsonNode node, String key) throws IOException {
        String value = node.path(key).asText("");
        if (value.length() > 1024) throw new IOException("Metadata too long");
        return value;
    }
}
