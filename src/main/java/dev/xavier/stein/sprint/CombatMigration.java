/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 *
 * Copyright (c) 2026 Breno Xavier
 */

package dev.xavier.stein.sprint;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import dev.xavier.stein.loader.api.Keys;
import dev.xavier.stein.loader.api.Log;

import java.io.File;
import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * Toggle sprint and Auto Walk used to live in Combat. On Sprint's first start (no
 * config/steinsprint.json yet), what the player had for toggle sprint comes along: whether it was
 * on, and the key they had chosen for it. Auto Walk's key comes along once, on the first start of a
 * Sprint that has Auto Walk ({@link SprintConfig#autoWalkFromCombat}), in the same way.
 *
 * <p>The keys are read from options.txt ({@code key_key.steincombat.toggleSprint:<code>} and {@code
 * key_key.steincombat.autoWalk:<code>}), where the game kept them, both in one pass before any key
 * is set ({@link OldKeys}): setting a key saves the options, and the game drops the lines of keys
 * nobody registers any more. A Combat without these keys copies the codes into its own file first
 * ({@code legacySprintKey} and {@code legacyAutoWalkKey} in config/steincombat.json), and that copy
 * is the fallback here.
 */
final class CombatMigration {

    /** The key's name in Combat, as the game saved it in options.txt. */
    private static final String OPTIONS_PREFIX = "key_key.steincombat.toggleSprint:";

    /** What a Combat without toggle sprint saves of the old key. */
    private static final String SAVED_KEY = "legacySprintKey";

    /** Combat's Auto Walk key in options.txt. */
    private static final String WALK_OPTIONS_PREFIX = "key_key.steincombat.autoWalk:";

    /** What a Combat without Auto Walk saves of its old key. */
    private static final String SAVED_WALK_KEY = "legacyAutoWalkKey";

    private CombatMigration() {}

    /** Combat's two key codes in options.txt (null: no line), read before any key is set. */
    static final class OldKeys {
        final Integer sprint;
        final Integer walk;

        private OldKeys(Integer sprint, Integer walk) {
            this.sprint = sprint;
            this.walk = walk;
        }

        /** Both lines, in one pass over options.txt. */
        static OldKeys read(File gameDir) {
            File options = new File(gameDir, "options.txt");
            Integer sprint = null;
            Integer walk = null;
            if (options.isFile()) {
                try {
                    // ISO-8859-1 never fails on read; the key lines are ASCII.
                    for (String line :
                            Files.readAllLines(options.toPath(), StandardCharsets.ISO_8859_1)) {
                        if (sprint == null) {
                            sprint = code(line, OPTIONS_PREFIX);
                        }
                        if (walk == null) {
                            walk = code(line, WALK_OPTIONS_PREFIX);
                        }
                    }
                } catch (IOException e) {
                    // unreadable: the defaults stay
                }
            }
            return new OldKeys(sprint, walk);
        }

        private static Integer code(String line, String prefix) {
            if (!line.startsWith(prefix)) {
                return null;
            }
            try {
                return Integer.parseInt(line.substring(prefix.length()).trim());
            } catch (NumberFormatException e) {
                return null;
            }
        }
    }

    /**
     * Brings Combat's toggle sprint into a new config and onto the toggle key. Only on the first
     * start: afterwards the player's choices here are the ones that count.
     */
    static void run(
            File gameDir,
            SprintConfig config,
            Keys.Binding sprintKey,
            Integer fromOptions,
            Log log) {
        JsonObject combat = readJson(new File(gameDir, "config/steincombat.json"));
        if (combat != null && combat.has("toggleSprint")) {
            config.toggleSprint = bool(combat.get("toggleSprint"), config.toggleSprint);
        }
        Integer key = fromOptions;
        if (key == null && combat != null && combat.has(SAVED_KEY)) {
            key = integer(combat.get(SAVED_KEY));
        }
        if (key != null && key != sprintKey.key()) {
            sprintKey.setKey(key);
        }
        if (combat != null || key != null) {
            log.info(
                    "brought toggle sprint over from Combat (on: "
                            + config.toggleSprint
                            + ", key: "
                            + (key == null ? "default" : key)
                            + ")");
        }
    }

    /**
     * Brings Combat's Auto Walk key onto Sprint's, once: from options.txt while the game still has
     * the line, otherwise from the copy a newer Combat keeps in its file. Without either the player
     * had the default (J), which is Sprint's default too.
     */
    static void runAutoWalk(File gameDir, Keys.Binding walkKey, Integer fromOptions, Log log) {
        Integer key = fromOptions;
        if (key == null) {
            JsonObject combat = readJson(new File(gameDir, "config/steincombat.json"));
            if (combat != null && combat.has(SAVED_WALK_KEY)) {
                key = integer(combat.get(SAVED_WALK_KEY));
            }
        }
        if (key != null && key != walkKey.key()) {
            walkKey.setKey(key);
            log.info("brought Auto Walk's key over from Combat (" + key + ")");
        } else if (key != null) {
            log.info("Auto Walk's key in Combat was the same as here (" + key + "), kept");
        }
    }

    @SuppressWarnings("deprecation") // the game's Gson only has the instance parse
    private static JsonObject readJson(File file) {
        if (!file.isFile()) {
            return null;
        }
        try (Reader r = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8)) {
            JsonElement e = new JsonParser().parse(r);
            return e.isJsonObject() ? e.getAsJsonObject() : null;
        } catch (Exception e) {
            return null; // a broken Combat file is Combat's problem: start from the defaults
        }
    }

    private static boolean bool(JsonElement e, boolean def) {
        try {
            return e.getAsBoolean();
        } catch (RuntimeException ex) {
            return def;
        }
    }

    private static Integer integer(JsonElement e) {
        try {
            return e.getAsInt();
        } catch (RuntimeException ex) {
            return null;
        }
    }
}
