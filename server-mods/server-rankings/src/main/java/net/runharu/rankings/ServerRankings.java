package net.runharu.rankings;

import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stat;
import net.minecraft.stats.Stats;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Score;
import net.minecraft.world.scores.Scoreboard;
import net.minecraft.world.scores.criteria.ObjectiveCriteria;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.fml.IExtensionPoint;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.NetworkConstants;
import org.slf4j.Logger;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/** Reads statistics only. No custom channels, world scans, or periodic disk access. */
@Mod("server_rankings")
public final class ServerRankings {
    private static final Logger LOG = LogUtils.getLogger();
    private static final String[] IDS = {"srv_mob", "srv_mine", "srv_dist", "srv_deaths"};
    private static final String[] TITLES = {"Mob討伐ランキング [1/4]", "採掘ランキング [2/4]", "移動距離ランキング(m) [3/4]", "デス数ランキング [4/4]"};
    private final Map<UUID, Entry> entries = new HashMap<>();
    private final List<Stat<Block>> miningStats = new ArrayList<>();
    private final List<Stat<ResourceLocation>> distanceStats = new ArrayList<>();
    private final Objective[] objectives = new Objective[IDS.length];
    private MinecraftServer server;
    private int ticks, page;
    private boolean visible = true;
    private long samples, totalNanos, maxNanos;
    private final TickTelemetry telemetry = new TickTelemetry();
    private final Map<UUID, TabState> tabStates = new HashMap<>();
    private double tabTps = 20, tabMspt;
    private long tabUpdates;
    private record Entry(String name, long kills, long mined, long cm, long deaths) {}
    private record TabState(Component base, Component last) {}

    public ServerRankings() {
        ModLoadingContext.get().registerExtensionPoint(IExtensionPoint.DisplayTest.class,
            () -> new IExtensionPoint.DisplayTest(() -> NetworkConstants.IGNORESERVERONLY, (remote, isServer) -> true));
        MinecraftForge.EVENT_BUS.addListener(this::started);
        MinecraftForge.EVENT_BUS.addListener(this::stopped);
        MinecraftForge.EVENT_BUS.addListener(this::tick);
        MinecraftForge.EVENT_BUS.addListener(this::login);
        MinecraftForge.EVENT_BUS.addListener(this::logout);
        MinecraftForge.EVENT_BUS.addListener(this::commands);
    }
    private void started(ServerStartedEvent event) {
        server = event.getServer(); ticks = page = 0; visible = true;
        samples = totalNanos = maxNanos = 0;
        telemetry.reset(); tabStates.clear(); tabUpdates = 0;
        tabTps = 20; tabMspt = 0;
        entries.clear(); miningStats.clear(); distanceStats.clear();
        for (Block block : BuiltInRegistries.BLOCK) miningStats.add(Stats.BLOCK_MINED.get(block));
        for (String name : RankTotals.DISTANCES) {
            ResourceLocation id = new ResourceLocation("minecraft", name);
            // StatType needs the registry's canonical value, not an equal newly-created key.
            ResourceLocation canonical = BuiltInRegistries.CUSTOM_STAT.get(id);
            if (canonical != null) distanceStats.add(Stats.CUSTOM.get(canonical));
        }
        Scoreboard board = server.getScoreboard();
        // Check all names before touching any existing objectives.
        for (String id : IDS) {
            Objective old = board.getObjective(id);
            if (old != null && old.getCriteria() != ObjectiveCriteria.DUMMY) {
                LOG.error("Rankings disabled: objective {} is already in use", id); server = null; return;
            }
        }
        for (int i = 0; i < IDS.length; i++) {
            Objective old = board.getObjective(IDS[i]);
            objectives[i] = old == null ? board.addObjective(IDS[i], ObjectiveCriteria.DUMMY,
                Component.literal(TITLES[i]).withStyle(ChatFormatting.GOLD), ObjectiveCriteria.RenderType.INTEGER) : old;
            objectives[i].setDisplayName(Component.literal(TITLES[i]).withStyle(ChatFormatting.GOLD));
            for (Score score : List.copyOf(board.getPlayerScores(objectives[i])))
                board.resetPlayerScore(score.getOwner(), objectives[i]);
        }
        importHistory(); entries.values().forEach(this::publish); showPage();
        LOG.info("Server rankings ready: {} historical players, {} block statistics; 1s/5s update, 30s rotation",
            entries.size(), miningStats.size());
    }
    private void importHistory() {
        Path dir = server.getWorldPath(LevelResource.ROOT).resolve("stats");
        if (!Files.isDirectory(dir)) return;
        try (var files = Files.list(dir)) {
            for (Path path : files.filter(p -> p.getFileName().toString().endsWith(".json")).sorted().toList()) {
                try (Reader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                    String filename = path.getFileName().toString();
                    UUID id = UUID.fromString(filename.substring(0, filename.length() - 5));
                    String name = server.getProfileCache() == null ? id.toString()
                        : server.getProfileCache().get(id).map(p -> p.getName()).orElse(id.toString());
                    var totals = RankTotals.fromJson(JsonParser.parseReader(reader).getAsJsonObject());
                    entries.put(id, new Entry(name, totals.kills(), totals.mined(), totals.cm(), totals.deaths()));
                } catch (Exception ex) { LOG.warn("Skipping ranking file {}: {}", path.getFileName(), ex.toString()); }
            }
        } catch (Exception ex) { LOG.warn("Cannot import ranking history: {}", ex.toString()); }
    }
    private void tick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || server == null) return;
        telemetry.record(System.nanoTime());
        ticks++;
        if (ticks % 20 == 0 && !server.getPlayerList().getPlayers().isEmpty()) {
            long start = System.nanoTime();
            tabTps = telemetry.tps();
            tabMspt = TickTelemetry.mspt(server.tickTimes);
            Component metrics = Component.literal(String.format(Locale.ROOT,
                "TPS %.1f  ·  MSPT %.1f ms", tabTps, tabMspt)).withStyle(ChatFormatting.GRAY);
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                refresh(player, ticks % 100 == 0);
                updateTab(player, metrics);
            }
            long elapsed = System.nanoTime() - start;
            samples++; totalNanos += elapsed; maxNanos = Math.max(maxNanos, elapsed);
        }
        if (ticks >= 600) { ticks = 0; page = (page + 1) % objectives.length; showPage(); }
    }
    private void refresh(ServerPlayer player, boolean includeMining) {
        Entry previous = entries.get(player.getUUID());
        long mined = previous == null ? 0 : previous.mined();
        if (includeMining || previous == null) {
            mined = 0;
            for (Stat<Block> stat : miningStats) mined += Math.max(0, player.getStats().getValue(stat));
        }
        long cm = 0;
        for (Stat<ResourceLocation> stat : distanceStats) cm += Math.max(0, player.getStats().getValue(stat));
        Entry entry = new Entry(player.getGameProfile().getName(),
            Math.max(0, player.getStats().getValue(Stats.CUSTOM.get(Stats.MOB_KILLS))), mined, cm,
            Math.max(0, player.getStats().getValue(Stats.CUSTOM.get(Stats.DEATHS))));
        if (previous != null && !previous.name().equals(entry.name()))
            for (Objective objective : objectives) server.getScoreboard().resetPlayerScore(previous.name(), objective);
        entries.put(player.getUUID(), entry); publish(entry);
    }
    private void publish(Entry entry) {
        long[] values = {entry.kills(), entry.mined(), entry.cm() / 100, entry.deaths()};
        for (int i = 0; i < objectives.length; i++) {
            Score score = server.getScoreboard().getOrCreatePlayerScore(entry.name(), objectives[i]);
            int value = RankTotals.score(values[i]);
            // Score itself suppresses unchanged updates, while publishing a new zero entry once.
            score.setScore(value);
        }
    }
    private void showPage() { if (server != null && visible) server.getScoreboard().setDisplayObjective(1, objectives[page]); }
    private void updateTab(ServerPlayer player, Component metrics) {
        Component current = player.getTabListHeader();
        if (current == null) current = Component.empty();
        TabState old = tabStates.get(player.getUUID());
        Component base = old != null && current.equals(old.last()) ? old.base() : current;
        Component header = base.getString().isEmpty() ? metrics.copy()
            : base.copy().append("\n").append(metrics);
        Component footer = player.getTabListFooter();
        player.setTabListHeaderFooter(header, footer == null ? Component.empty() : footer);
        tabStates.put(player.getUUID(), new TabState(base.copy(), header.copy()));
        tabUpdates++;
    }
    private void login(PlayerEvent.PlayerLoggedInEvent event) {
        if (server != null && event.getEntity() instanceof ServerPlayer player) refresh(player, true);
    }
    private void logout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (server != null && event.getEntity() instanceof ServerPlayer player) {
            refresh(player, true); tabStates.remove(player.getUUID());
        }
    }
    private void stopped(ServerStoppedEvent event) {
        server = null; entries.clear(); miningStats.clear(); distanceStats.clear(); tabStates.clear();
    }
    private void commands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("serverrank").requires(s -> s.hasPermission(2))
            .then(Commands.literal("status").executes(c -> {
                String status = String.format(Locale.ROOT,
                    "ServerRankings active=%s players=%d blocks=%d page=%s visible=%s sample_avg_ms=%.3f sample_max_ms=%.3f tab_tps=%.2f tab_mspt=%.2f tab_updates=%d",
                    server != null, entries.size(), miningStats.size(), IDS[page], visible,
                    samples == 0 ? 0 : totalNanos / (double) samples / 1_000_000, maxNanos / 1_000_000.0,
                    tabTps, tabMspt, tabUpdates);
                c.getSource().sendSuccess(() -> Component.literal(status), false); return 1;
            }))
            .then(Commands.literal("hide").executes(c -> {
                visible = false; Scoreboard board = c.getSource().getServer().getScoreboard();
                Objective shown = board.getDisplayObjective(1);
                if (shown != null && List.of(IDS).contains(shown.getName())) board.setDisplayObjective(1, null);
                c.getSource().sendSuccess(() -> Component.literal("Rankings hidden until /serverrank show or restart."), false); return 1;
            }))
            .then(Commands.literal("show").executes(c -> {
                visible = true; showPage();
                c.getSource().sendSuccess(() -> Component.literal("Ranking sidebar enabled."), false); return 1;
            })));
    }
}
