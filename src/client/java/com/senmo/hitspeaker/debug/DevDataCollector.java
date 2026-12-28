package com.senmo.hitspeaker.debug;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.senmo.hitspeaker.BuildInfo;
import com.senmo.hitspeaker.audio.TrackOption;
import com.senmo.hitspeaker.audio.TrackPack;
import com.senmo.hitspeaker.config.ConfigManager;
import com.senmo.hitspeaker.config.HitSpeakerConfig;
import com.senmo.hitspeaker.logic.AttackTracker;
import com.senmo.hitspeaker.logic.HeldItemTracker;
import com.senmo.hitspeaker.logic.HitSpeakerEngine;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.GameType;

/** 仅开发版启用的本地调试采集：击杀消息、聊天、策略/优先级、曲目与当前手持物品。 */
public final class DevDataCollector {
	private static final Gson PRETTY = new GsonBuilder().disableHtmlEscaping().setPrettyPrinting().create();
	private static final DateTimeFormatter DUMP_TIME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss-SSS");

	private final Minecraft mc;
	private final HitSpeakerEngine engine;
	private boolean active = true;
	private long tickCounter;
	private long lastSnapshotTick = -100000;

	public DevDataCollector(Minecraft mc, HitSpeakerEngine engine) {
		this.mc = mc;
		this.engine = engine;
	}

	public boolean isActive() {
		return active;
	}

	public void setActive(boolean active) {
		this.active = active;
	}

	public boolean enabled() {
		return BuildInfo.isDev() && active && ConfigManager.get().devDataCollection && engine.policyEnabled();
	}

	public void logChat(Component message, boolean overlay, boolean playerChat) {
		if (!enabled()) {
			return;
		}
		JsonObject data = new JsonObject();
		data.addProperty("channel", playerChat ? "player" : (overlay ? "actionbar" : "system"));
		data.addProperty("overlay", overlay);
		data.addProperty("text", message.getString());
		data.addProperty("component", message.toString());
		DebugLogger.event("chat", "收到消息", data);
	}

	public void tick() {
		if (!enabled() || mc.level == null || mc.player == null) {
			return;
		}
		tickCounter++;
		int interval = ConfigManager.get().devSnapshotIntervalTicks;
		if (tickCounter - lastSnapshotTick >= interval) {
			lastSnapshotTick = tickCounter;
			JsonObject data = buildSnapshot("定时快照");
			DebugLogger.event("snapshot", "状态快照", data);
		}
	}

	private JsonObject buildSnapshot(String trigger) {
		JsonObject root = new JsonObject();
		root.addProperty("time", LocalDateTime.now().toString());
		root.addProperty("trigger", trigger);
		root.addProperty("version", BuildInfo.version());
		root.addProperty("devBuild", BuildInfo.isDev());

		ClientPacketListener connection = mc.getConnection();
		JsonObject server = new JsonObject();
		ServerData serverData = mc.getCurrentServer();
		server.addProperty("name", serverData == null ? "单人/局域网" : serverData.name);
		server.addProperty("ip", serverData == null ? "" : serverData.ip);
		server.addProperty("brand", connection == null ? "" : String.valueOf(connection.serverBrand()));
		root.add("server", server);

		HitSpeakerConfig cfg = ConfigManager.get();
		JsonObject logic = new JsonObject();
		logic.addProperty("globalEnabled", engine.globalEnabled());
		logic.addProperty("manualMusicEnabled", engine.manualMusicEnabled());
		logic.addProperty("targetServer", engine.targetServer());
		logic.addProperty("serverOverrideEnabled", engine.serverOverrideEnabled());
		logic.addProperty("policyEnabled", engine.policyEnabled());
		logic.addProperty("policyReason", engine.policyReason());
		logic.addProperty("priority", cfg.priority);
		logic.addProperty("otherMusicPriority", engine.otherMusicPriority());
		logic.addProperty("musicPlaying", engine.music().isPlaying());
		logic.addProperty("weaponFilterEnabled", cfg.weaponFilterEnabled);
		JsonArray allowed = new JsonArray();
		for (String entry : cfg.allowedWeapons) {
			allowed.add(entry);
		}
		logic.add("allowedWeapons", allowed);
		logic.addProperty("lastKillMessage", engine.lastKillLabel());
		logic.addProperty("lastBlockedReason", engine.lastBlockedReason());
		logic.addProperty("teamLabel", String.valueOf(engine.killDetector().currentTeamLabel(mc)));
		HeldItemTracker.Sample held = engine.heldItemTracker().current();
		if (held != null) {
			logic.addProperty("heldItem", held.id());
			logic.addProperty("heldName", held.name());
		}
		JsonArray recentAttacks = new JsonArray();
		for (AttackTracker.Attack attack : engine.attackTracker().recent(engine.tickCounter())) {
			JsonObject a = new JsonObject();
			a.addProperty("victim", attack.victim());
			a.addProperty("item", attack.itemId());
			a.addProperty("itemName", attack.itemName());
			a.addProperty("ageTicks", engine.tickCounter() - attack.tick());
			recentAttacks.add(a);
		}
		logic.add("recentAttacks", recentAttacks);
		JsonArray tracks = new JsonArray();
		for (TrackOption option : engine.trackManager().options()) {
			JsonObject t = new JsonObject();
			t.addProperty("event", option.eventId().toString());
			t.addProperty("label", option.label());
			t.addProperty("builtin", option.builtin());
			tracks.add(t);
		}
		logic.add("tracks", tracks);
		logic.addProperty("trackPackApplied", TrackPack.isApplied());
		root.add("logic", logic);

		JsonArray tab = new JsonArray();
		if (connection != null) {
			for (PlayerInfo info : connection.getOnlinePlayers()) {
				JsonObject p = new JsonObject();
				p.addProperty("name", info.getProfile().name());
				p.addProperty("gameMode", info.getGameMode() == null ? "" : info.getGameMode().name());
				p.addProperty("latency", info.getLatency());
				Component display = info.getTabListDisplayName();
				p.addProperty("displayName", display == null ? "" : display.getString());
				tab.add(p);
			}
		}
		root.add("tab", tab);
		return root;
	}

	public Path dumpNow() {
		JsonObject data = buildSnapshot("手动导出");
		Path dir = mc.gameDirectory.toPath().resolve("logs").resolve("hitspeaker");
		Path file = dir.resolve("dump-" + LocalDateTime.now().format(DUMP_TIME) + ".json");
		try {
			Files.createDirectories(dir);
			Files.writeString(file, PRETTY.toJson(data), StandardCharsets.UTF_8);
			DebugLogger.event("snapshot_dump", "已手动导出快照：" + file);
			return file;
		} catch (Exception e) {
			DebugLogger.error("写快照文件失败", e);
			return null;
		}
	}
}
