package com.sourceadmin.modules.server;

import com.sourceadmin.SourceAdmin;
import com.sourceadmin.core.Permissions;
import com.sourceadmin.core.PlayerLookupService.Target;
import com.sourceadmin.modules.world.WorldService;
import com.sourceadmin.utilities.Placeholders;
import com.sourceadmin.utilities.TextUtil;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Server-wide controls. Dangerous actions are confirmed in the GUI; nothing here runs player-supplied commands. */
public final class ServerService {

    public record CommandEntry(String id, String command, String material, String name, boolean confirm) {
    }

    public record Performance(double tps1, double tps5, double tps15, double mspt, long usedMb, long maxMb,
                              int players, int entities, int chunks) {
    }

    private static final int HISTORY_SIZE = 50;

    private final SourceAdmin plugin;
    private final WorldService worlds;
    private final Deque<String> history = new ArrayDeque<>();

    public ServerService(SourceAdmin plugin, WorldService worlds) {
        this.plugin = plugin;
        this.worlds = worlds;
    }

    private FileConfiguration cfg() {
        return plugin.configuration().get("server.yml");
    }

    private boolean allowed(CommandSender actor, String permission) {
        return plugin.permissions().require(actor, permission);
    }

    private void audit(CommandSender actor, String action, String details) {
        plugin.audit().ifPresent(a -> a.log(actor, "server." + action, null, details));
    }

    // ------------------------------------------------------------------ all overworld-type worlds

    private List<World> normalWorlds() {
        List<World> result = new ArrayList<>();
        for (World world : plugin.getServer().getWorlds()) {
            if (world.getEnvironment() == World.Environment.NORMAL) {
                result.add(world);
            }
        }
        return result;
    }

    public void setTimeAll(CommandSender actor, long ticks, String label) {
        if (allowed(actor, Permissions.SERVER_MANAGE)) {
            normalWorlds().forEach(w -> worlds.setTime(actor, w, ticks, label));
        }
    }

    public void setWeatherAll(CommandSender actor, WorldService.Weather weather) {
        if (allowed(actor, Permissions.SERVER_MANAGE)) {
            normalWorlds().forEach(w -> worlds.setWeather(actor, w, weather));
        }
    }

    public void cycleDifficultyAll(CommandSender actor) {
        if (allowed(actor, Permissions.SERVER_MANAGE)) {
            normalWorlds().forEach(w -> worlds.cycleDifficulty(actor, w));
        }
    }

    public void togglePvpAll(CommandSender actor) {
        if (allowed(actor, Permissions.SERVER_MANAGE)) {
            normalWorlds().forEach(w -> worlds.togglePvp(actor, w));
        }
    }

    // ------------------------------------------------------------------ game rules

    public List<String> gameRules() {
        return cfg().getStringList("gamerules");
    }

    /** Only whitelisted rule names and true/false values reach the console command. */
    public void setGameRule(CommandSender actor, String rule, boolean value) {
        if (!allowed(actor, Permissions.SERVER_MANAGE)) {
            return;
        }
        if (!gameRules().contains(rule) || !rule.matches("[A-Za-z_]{1,64}")) {
            plugin.languages().send(actor, "server.msg.rule-not-allowed");
            return;
        }
        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "gamerule " + rule + " " + value);
        plugin.languages().send(actor, "server.msg.rule-set", Placeholders.of("rule", rule, "value", String.valueOf(value)));
        audit(actor, "gamerule", rule + "=" + value);
    }

    // ------------------------------------------------------------------ whitelist and operators

    public boolean whitelistEnabled() {
        return Bukkit.hasWhitelist();
    }

    public void toggleWhitelist(CommandSender actor) {
        if (!allowed(actor, Permissions.SERVER_MANAGE)) {
            return;
        }
        Bukkit.setWhitelist(!Bukkit.hasWhitelist());
        plugin.languages().send(actor, Bukkit.hasWhitelist() ? "server.msg.whitelist-on" : "server.msg.whitelist-off");
        audit(actor, "whitelist", String.valueOf(Bukkit.hasWhitelist()));
    }

    public List<OfflinePlayer> whitelisted() {
        List<OfflinePlayer> list = new ArrayList<>(Bukkit.getWhitelistedPlayers());
        list.sort(Comparator.comparing(p -> p.getName() == null ? "" : p.getName().toLowerCase(Locale.ROOT)));
        return list;
    }

    public void setWhitelisted(CommandSender actor, Target target, boolean value) {
        if (!allowed(actor, Permissions.SERVER_MANAGE)) {
            return;
        }
        OfflinePlayer player = Bukkit.getOfflinePlayer(target.uuid());
        player.setWhitelisted(value);
        plugin.languages().send(actor, value ? "server.msg.whitelist-added" : "server.msg.whitelist-removed",
                Placeholders.of("player", target.name()));
        plugin.audit().ifPresent(a -> a.log(actor, "server.whitelist." + (value ? "add" : "remove"), target.uuid(), null));
    }

    public List<OfflinePlayer> operators() {
        Set<OfflinePlayer> ops = Bukkit.getOperators();
        List<OfflinePlayer> list = new ArrayList<>(ops);
        list.sort(Comparator.comparing(p -> p.getName() == null ? "" : p.getName().toLowerCase(Locale.ROOT)));
        return list;
    }

    public void setOperator(CommandSender actor, Target target, boolean value) {
        if (!allowed(actor, Permissions.SERVER_OPERATORS)) {
            return;
        }
        OfflinePlayer player = Bukkit.getOfflinePlayer(target.uuid());
        player.setOp(value);
        plugin.languages().send(actor, value ? "server.msg.op-added" : "server.msg.op-removed",
                Placeholders.of("player", target.name()));
        plugin.audit().ifPresent(a -> a.log(actor, "server.op." + (value ? "add" : "remove"), target.uuid(), null));
    }

    // ------------------------------------------------------------------ announcements

    public void announce(CommandSender actor, String message) {
        if (!allowed(actor, Permissions.SERVER_MANAGE)) {
            return;
        }
        String format = cfg().getString("announcement.format", "{message}");
        String text = Placeholders.of("message", message).apply(TextUtil.legacyToMiniMessage(format));
        Bukkit.broadcast(TextUtil.deserialize(text));
        audit(actor, "announce", message);
    }

    // ------------------------------------------------------------------ command center

    public List<CommandEntry> commands() {
        List<CommandEntry> list = new ArrayList<>();
        for (String id : plugin.configuration().childKeys("server.yml", "commands")) {
            String base = "commands." + id + ".";
            String command = cfg().getString(base + "command", "").trim();
            if (command.isEmpty()) {
                continue;
            }
            list.add(new CommandEntry(id, command, cfg().getString(base + "material", "PAPER"),
                    cfg().getString(base + "name", id), cfg().getBoolean(base + "confirm", true)));
        }
        return list;
    }

    public void runCommand(CommandSender actor, String id) {
        if (!allowed(actor, Permissions.SERVER_COMMANDS)) {
            return;
        }
        CommandEntry entry = commands().stream().filter(c -> c.id().equals(id)).findFirst().orElse(null);
        if (entry == null) {
            plugin.languages().send(actor, "server.msg.command-unknown");
            return;
        }
        boolean ok = Bukkit.dispatchCommand(Bukkit.getConsoleSender(), entry.command());
        synchronized (history) {
            history.addFirst(actor.getName() + ": /" + entry.command());
            while (history.size() > HISTORY_SIZE) {
                history.pollLast();
            }
        }
        plugin.languages().send(actor, ok ? "server.msg.command-ran" : "server.msg.command-failed",
                Placeholders.of("command", entry.command()));
        audit(actor, "command", entry.command());
    }

    public List<String> commandHistory() {
        synchronized (history) {
            return new ArrayList<>(history);
        }
    }

    // ------------------------------------------------------------------ performance

    public Performance performance() {
        double[] tps = Bukkit.getTPS();
        Runtime runtime = Runtime.getRuntime();
        int entities = 0;
        int chunks = 0;
        for (World world : Bukkit.getWorlds()) {
            entities += world.getEntityCount();
            chunks += world.getChunkCount();
        }
        long used = (runtime.totalMemory() - runtime.freeMemory()) / (1024 * 1024);
        return new Performance(tps.length > 0 ? tps[0] : 20.0, tps.length > 1 ? tps[1] : 20.0, tps.length > 2 ? tps[2] : 20.0,
                Bukkit.getAverageTickTime(), used, runtime.maxMemory() / (1024 * 1024),
                Bukkit.getOnlinePlayers().size(), entities, chunks);
    }

    public List<Player> online() {
        return new ArrayList<>(Bukkit.getOnlinePlayers());
    }
}
