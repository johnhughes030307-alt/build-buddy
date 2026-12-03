package com.buildbuddy.client;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Tutorial checklist read from .minecraft/config/buildbuddy_steps.txt.
 * One step per line. Lines starting with # are ignored.
 * Edit the file while playing; it reloads every time you change step.
 */
final class TutorialSteps {
    private TutorialSteps() {}

    private static final String EXAMPLE = """
            # Build Buddy tutorial steps - one step per line.
            # Write the steps from the video you are following, then press ] and [ in game.
            # Lines starting with # are ignored. Delete these examples and add your own!
            Mark the two corners of the build with G
            Dig out the floor area (check the size on screen)
            Place the outer wall, layer 1
            Place hoppers along the bottom
            Add chests under the hoppers
            Build the walls up to layer 5
            Add the water streams
            Light it up and test it!
            """;

    private static final List<String> steps = new ArrayList<>();
    private static int index = 0;

    private static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("buildbuddy_steps.txt");
    }

    static void load() {
        Path path = path();
        try {
            if (!Files.exists(path)) {
                Files.createDirectories(path.getParent());
                Files.writeString(path, EXAMPLE, StandardCharsets.UTF_8);
            }
            List<String> loaded = new ArrayList<>();
            for (String line : Files.readAllLines(path, StandardCharsets.UTF_8)) {
                String t = line.strip();
                if (!t.isEmpty() && !t.startsWith("#")) loaded.add(t);
            }
            steps.clear();
            steps.addAll(loaded);
            if (index >= steps.size()) index = Math.max(0, steps.size() - 1);
        } catch (IOException e) {
            BuildBuddyClient.LOGGER.warn("Could not read buildbuddy_steps.txt", e);
        }
    }

    static void next() {
        if (index < steps.size() - 1) index++;
    }

    static void previous() {
        if (index > 0) index--;
    }

    static boolean isEmpty() {
        return steps.isEmpty();
    }

    static String current() {
        return steps.isEmpty() ? "" : steps.get(index);
    }

    static String upcoming() {
        return index + 1 < steps.size() ? steps.get(index + 1) : "";
    }

    static String position() {
        return steps.isEmpty() ? "0/0" : (index + 1) + "/" + steps.size();
    }

    static float progress() {
        return steps.isEmpty() ? 0F : (index + 1) / (float) steps.size();
    }
}
