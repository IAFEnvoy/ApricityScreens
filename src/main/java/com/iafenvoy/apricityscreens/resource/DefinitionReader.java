package com.iafenvoy.apricityscreens.resource;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.IOException;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * A reload-local cache of parsed definitions. Parent nodes are never mutated.
 */
final class DefinitionReader {
    private final ResourceManager manager;
    private final String directory;
    private final Map<Identifier, JsonObject> parsed = new HashMap<>();

    DefinitionReader(ResourceManager manager, String directory) {
        this.manager = manager;
        this.directory = "apricity_screens/" + directory + "/";
    }

    JsonObject read(Identifier file, Resource resource) throws IOException {
        Set<Identifier> path = new LinkedHashSet<>();
        JsonObject result = new JsonObject();
        while (true) {
            if (!path.add(file) || path.size() > 16)
                throw new IOException("Invalid extends chain " + path + " -> " + file);
            JsonObject current = this.parsed.get(file);
            if (current == null) {
                current = JsonParser.parseString(Theme.read(resource)).getAsJsonObject();
                this.parsed.put(file, current);
            }
            for (Map.Entry<String, JsonElement> entry : current.entrySet()) {
                String key = entry.getKey();
                if (key.equals("extends") || path.size() > 1 && (key.equals("hotkey") || key.equals("abstract")))
                    continue;
                if (key.equals("parameters") || key.equals("language_variants")) {
                    if (!result.has(key)) result.add(key, new JsonObject());
                    JsonObject map = result.getAsJsonObject(key);
                    for (Map.Entry<String, JsonElement> member : entry.getValue().getAsJsonObject().entrySet())
                        if (!map.has(member.getKey())) map.add(member.getKey(), member.getValue());
                } else if (!result.has(key)) result.add(key, entry.getValue());
            }
            if (!current.has("extends")) return result;
            String id = current.get("extends").getAsString();
            if (!PageMarkup.safePath(id) || id.startsWith("/")) throw new IOException("Invalid parent " + id);
            file = Identifier.parse(id).withPath(name -> this.directory + name + ".json");
            resource = this.manager.getResourceOrThrow(file);
        }
    }
}
