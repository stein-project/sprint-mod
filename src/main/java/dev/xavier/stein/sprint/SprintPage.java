/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 *
 * Copyright (c) 2026 Breno Xavier
 */

package dev.xavier.stein.sprint;

import dev.xavier.stein.loader.api.Keys;
import dev.xavier.stein.loader.api.Lang;
import dev.xavier.stein.loader.api.Option;
import dev.xavier.stein.loader.api.Page;

import net.minecraft.client.settings.GameSettings;

/**
 * Sprint's page in the Panel: the two toggles and Auto Walk with their keys, and how the game's own
 * keys behave. The HUD text's options live on the element itself (HUD editor).
 */
final class SprintPage {

    /** Sub-options are indented under their option. */
    private static final String INDENT = "  ";

    private SprintPage() {}

    /** Builds the page; the Panel calls it every time it opens. */
    static void build(SteinSprint mod, Page page) {
        SprintConfig c = mod.config();
        page.icon("run");

        page.section(Lang.tr("steinsprint.section.sprint"));
        page.option(
                Option.toggle(
                                Lang.tr("steinsprint.toggleSprint"),
                                () -> c.toggleSprint,
                                v -> {
                                    c.toggleSprint = v;
                                    mod.save();
                                })
                        .withKey(mod.sprintKey::key, mod.sprintKey::setKey)
                        .describe(Lang.tr("steinsprint.toggleSprint.desc")));
        page.option(
                Option.toggle(
                                Lang.tr("steinsprint.doubleTapSprint"),
                                () -> c.doubleTapSprint,
                                v -> {
                                    c.doubleTapSprint = v;
                                    mod.save();
                                })
                        .describe(Lang.tr("steinsprint.doubleTapSprint.desc")));

        page.section(Lang.tr("steinsprint.section.sneak"));
        page.option(
                Option.toggle(
                                Lang.tr("steinsprint.toggleSneak"),
                                () -> c.toggleSneak,
                                v -> {
                                    c.toggleSneak = v;
                                    mod.save();
                                })
                        .withKey(mod.sneakKey::key, mod.sneakKey::setKey)
                        .describe(Lang.tr("steinsprint.toggleSneak.desc")));
        page.option(
                Option.toggle(
                        INDENT + Lang.tr("steinsprint.unsneakOnFly"),
                        () -> c.unsneakOnFly,
                        v -> {
                            c.unsneakOnFly = v;
                            mod.save();
                        }));

        // Auto Walk: its key starts and stops it (not saved: it starts off every session); with
        // toggle sprint on, the walk is a sprint.
        page.section(Lang.tr("steinsprint.section.walk"));
        AutoWalk walk = mod.autoWalk;
        page.option(
                Option.toggle(Lang.tr("steinsprint.autoWalk"), () -> walk.on, v -> walk.on = v)
                        .withKey(mod.walkKey::key, mod.walkKey::setKey)
                        .describe(Lang.tr("steinsprint.autoWalk.desc")));

        page.section(Lang.tr("steinsprint.section.keys"));
        // The keys as the player has them now (Ctrl and Shift unless moved): the page is built
        // again each time the Panel opens.
        String sprint = keyName(Keys.GameKey.SPRINT);
        String sneak = keyName(Keys.GameKey.SNEAK);
        page.option(
                Option.toggle(
                                Lang.tr("steinsprint.gameKeysToggle", sprint, sneak),
                                () -> c.gameKeysToggle,
                                v -> {
                                    c.gameKeysToggle = v;
                                    mod.save();
                                })
                        .describe(Lang.tr("steinsprint.gameKeysToggle.desc", sprint, sneak)));
        page.restore(
                () -> {
                    SprintConfig d = new SprintConfig();
                    c.toggleSprint = d.toggleSprint;
                    c.toggleSneak = d.toggleSneak;
                    c.doubleTapSprint = d.doubleTapSprint;
                    c.unsneakOnFly = d.unsneakOnFly;
                    c.gameKeysToggle = d.gameKeysToggle;
                    mod.save();
                    mod.sprintKey.setKey(Keys.KEY_G);
                    mod.sneakKey.setKey(Keys.KEY_NONE);
                    mod.walkKey.setKey(Keys.KEY_J);
                });
    }

    /** The name the Controls screen shows for the game key's current key. */
    private static String keyName(Keys.GameKey key) {
        return GameSettings.getKeyDisplayString(Keys.game(key).key());
    }
}
