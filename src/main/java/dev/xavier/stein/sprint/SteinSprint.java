/*
 * This Source Code Form is subject to the terms of the Mozilla Public
 * License, v. 2.0. If a copy of the MPL was not distributed with this
 * file, You can obtain one at https://mozilla.org/MPL/2.0/.
 *
 * Copyright (c) 2026 Breno Xavier
 */

package dev.xavier.stein.sprint;

import dev.xavier.stein.loader.api.Chat;
import dev.xavier.stein.loader.api.Entities;
import dev.xavier.stein.loader.api.Hud;
import dev.xavier.stein.loader.api.Keys;
import dev.xavier.stein.loader.api.Lang;
import dev.xavier.stein.loader.api.ModConfig;
import dev.xavier.stein.loader.api.ModContext;
import dev.xavier.stein.loader.api.Page;
import dev.xavier.stein.loader.api.Screens;
import dev.xavier.stein.loader.api.Server;
import dev.xavier.stein.loader.api.SteinMod;
import dev.xavier.stein.loader.api.event.ClientTick;
import dev.xavier.stein.loader.api.event.Events;
import dev.xavier.stein.loader.api.event.GameStarted;
import dev.xavier.stein.loader.api.event.ServerJoined;
import dev.xavier.stein.loader.api.helpers.Gameplay;

import java.io.File;

/**
 * Sprint: toggle sprint, toggle sneak and Auto Walk, and the movement state on the HUD.
 *
 * <p>The mod only holds the game's keys ({@link HeldKey}); the game decides, by its own rules,
 * whether the player sprints or sneaks. Nothing about the movement changes, so it plays the same on
 * any server — and a server can still turn any of them off ({@code toggleSprint}, {@code
 * toggleSneak}, {@code autoWalk} in steinmod.json's features).
 *
 * <p>Every tick, in this order: the key presses, toggle sprint, toggle sneak, Auto Walk. Mods that
 * depend on Sprint (Combat's W-tap, through {@link dev.xavier.stein.sprint.api.Sprint}) tick after
 * it: the tick listens at {@link #TICK_PRIORITY}, before every listener at the default priority.
 */
public final class SteinSprint implements SteinMod {

    static final String MOD_ID = "steinsprint";

    private static final String CATEGORY = "key.categories.steinsprint";

    /**
     * The priority of Sprint's tick: just before the default one, so a mod that depends on Sprint
     * (and ticks at the default priority) sees this tick's toggles, as when mods ticked in
     * dependency order.
     */
    public static final int TICK_PRIORITY = Events.DEFAULT_PRIORITY - 1;

    private static SteinSprint instance;

    private final ModContext ctx = ModContext.of(this);

    private ModConfig<SprintConfig> config;

    final HeldKey sprint = new HeldKey(Keys.GameKey.SPRINT);
    final HeldKey sneak = new HeldKey(Keys.GameKey.SNEAK);
    final AutoWalk autoWalk = new AutoWalk();

    Keys.Binding sprintKey;
    Keys.Binding sneakKey;
    Keys.Binding walkKey;

    /**
     * The game's own keys were physically down last tick (for {@link SprintConfig#gameKeysToggle}).
     */
    private boolean gameSprintWasDown;

    private boolean gameSneakWasDown;

    /** The player was flying last tick (for {@link SprintConfig#unsneakOnFly}). */
    private boolean wasFlying;

    /**
     * What the double tap was last set to on the game: 1 on, 0 off, -1 not set yet (start, back
     * from a suspension, a new world), so it is set again on the next tick.
     */
    private int doubleTapSet = -1;

    /** Registers the mod's listeners; the rest starts with the game. */
    public SteinSprint() {
        Events.on(GameStarted.class, e -> start());
        Events.on(ClientTick.End.class, TICK_PRIORITY, e -> tick());
        // A new world: the double tap is set on the game again on the next tick.
        Events.on(ServerJoined.class, e -> doubleTapSet = -1);
    }

    /** The running mod, or null before it starts. */
    public static SteinSprint instance() {
        return instance;
    }

    SprintConfig config() {
        return config.get();
    }

    void save() {
        config.save();
    }

    /** After the game started: the config, the keys and the HUD element. */
    private void start() {
        File file = ctx.configFile();
        boolean firstStart = !file.isFile();
        File gameDir = file.getParentFile().getParentFile();
        // Combat's two old keys, read in one go before any key is set: setting one saves
        // options.txt, and the game then drops the lines of keys nobody registers any more.
        CombatMigration.OldKeys old = CombatMigration.OldKeys.read(gameDir);
        config = ctx.config(SprintConfig.class);
        config().normalize();
        sprintKey = Keys.bind("key.steinsprint.toggleSprint", Keys.KEY_G, CATEGORY);
        sneakKey = Keys.bind("key.steinsprint.toggleSneak", Keys.KEY_NONE, CATEGORY);
        walkKey = Keys.bind("key.steinsprint.autoWalk", Keys.KEY_J, CATEGORY);
        boolean walkMoved = !config().autoWalkFromCombat;
        if (firstStart) {
            CombatMigration.run(gameDir, config(), sprintKey, old.sprint, log());
        }
        if (walkMoved) {
            CombatMigration.runAutoWalk(gameDir, walkKey, old.walk, log());
            config().autoWalkFromCombat = true;
        }
        if (firstStart || walkMoved) {
            save();
        }
        Hud.register(new StatusHud(this));
        instance = this;
    }

    dev.xavier.stein.loader.api.Log log() {
        return ctx.log();
    }

    /** End of every client tick: the keys, then the toggles. */
    private void tick() {
        if (config == null) {
            return;
        }
        SprintConfig c = config();
        handleKeys(c);
        Object me = Entities.self();
        boolean inGame = me != null && !Screens.isOpen();
        boolean flying = me != null && Entities.isFlying(me);
        if (flying && !wasFlying && c.unsneakOnFly && c.toggleSneak) {
            c.toggleSneak = false;
            save();
        }
        wasFlying = flying;
        // Each tick: a server can take a toggle away, and give it back, at any moment.
        sprint.tick(inGame && c.toggleSprint && Server.allows("toggleSprint"));
        sneak.tick(inGame && c.toggleSneak && Server.allows("toggleSneak"));
        autoWalk.tick(Server.allows("autoWalk"));
        int doubleTap = c.doubleTapSprint ? 1 : 0;
        if (doubleTap != doubleTapSet) {
            doubleTapSet = doubleTap;
            Gameplay.setDoubleTapSprint(c.doubleTapSprint);
        }
    }

    /** The presses since the last tick: the mod's keys, and the game's when they also toggle. */
    private void handleKeys(SprintConfig c) {
        while (sprintKey.consumeClick()) {
            toggleSprint(c);
        }
        while (sneakKey.consumeClick()) {
            toggleSneak(c);
        }
        while (walkKey.consumeClick()) {
            toggleWalk();
        }
        boolean sprintDown = sprint.physicallyDown();
        boolean sneakDown = sneak.physicallyDown();
        if (c.gameKeysToggle && !Screens.isOpen() && Entities.self() != null) {
            if (sprintDown && !gameSprintWasDown) {
                toggleSprint(c);
            }
            if (sneakDown && !gameSneakWasDown) {
                toggleSneak(c);
            }
        }
        gameSprintWasDown = sprintDown;
        gameSneakWasDown = sneakDown;
    }

    /** Auto Walk's key: on and off (where the server allows it), said on the action bar. */
    private void toggleWalk() {
        if (!Server.allows("autoWalk")) {
            return;
        }
        autoWalk.toggle();
        Chat.actionBar(
                Lang.tr(
                        autoWalk.on ? "steinsprint.on" : "steinsprint.off",
                        Lang.tr("key.steinsprint.autoWalk")));
    }

    private void toggleSprint(SprintConfig c) {
        if (!Server.allows("toggleSprint")) {
            return;
        }
        c.toggleSprint = !c.toggleSprint;
        save();
        Chat.actionBar(
                Lang.tr(
                        c.toggleSprint ? "steinsprint.on" : "steinsprint.off",
                        Lang.tr("key.steinsprint.toggleSprint")));
    }

    private void toggleSneak(SprintConfig c) {
        if (!Server.allows("toggleSneak")) {
            return;
        }
        c.toggleSneak = !c.toggleSneak;
        save();
        Chat.actionBar(
                Lang.tr(
                        c.toggleSneak ? "steinsprint.on" : "steinsprint.off",
                        Lang.tr("key.steinsprint.toggleSneak")));
    }

    /** Toggle sprint is holding the game's sprint key (for the public API). */
    public boolean sprintHolding() {
        return sprint.holding();
    }

    /**
     * The sprint reset for the public API: stop sprinting now and let go of the key until the next
     * tick, so the client tells the server it stopped and, a tick later, that it started.
     */
    public boolean resetSprint() {
        if (!sprint.holding()) {
            return false;
        }
        Gameplay.stopSprinting();
        return sprint.release();
    }

    @Override
    public void onSuspend() {
        // The Loader already let go of the keys; the double tap goes back to the game's.
        Gameplay.setDoubleTapSprint(true);
        doubleTapSet = -1;
        sprint.tick(false);
        sneak.tick(false);
        autoWalk.stop();
    }

    /** Back from a suspension: the double tap is set on the game again on the next tick. */
    @Override
    public void onResume() {
        doubleTapSet = -1;
    }

    @Override
    public void onPage(Page page) {
        SprintPage.build(this, page);
    }
}
