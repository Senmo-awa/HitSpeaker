package com.senmo.hitspeaker.logic;

import com.google.gson.JsonObject;
import com.senmo.hitspeaker.BuildInfo;
import com.senmo.hitspeaker.audio.MusicController;
import com.senmo.hitspeaker.audio.TrackManager;
import com.senmo.hitspeaker.audio.TrackOption;
import com.senmo.hitspeaker.audio.TrackPack;
import com.senmo.hitspeaker.config.ConfigManager;
import com.senmo.hitspeaker.config.HitSpeakerConfig;
import com.senmo.hitspeaker.debug.DebugLogger;
import com.senmo.hitspeaker.integration.PriorityArbiter;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/** 打到音响了 的客户端核心状态机。 */
public final class HitSpeakerEngine {
	private final Minecraft mc;
	private final MusicController music;
	private final TrackManager trackManager = new TrackManager();
	private final KillDetector killDetector = new KillDetector();
	private final HeldItemTracker heldItemTracker = new HeldItemTracker();
	private final AttackTracker attackTracker = new AttackTracker();
	private final PriorityArbiter priorityArbiter = new PriorityArbiter(PriorityArbiter.HITSPEAKER_KEY, PriorityArbiter.AUTORAINLOVE_KEY);

	private ClientPacketListener lastConnection;
	private net.minecraft.client.multiplayer.ClientLevel lastLevel;
	private Object lastDimension;
	private boolean inWorld;
	private boolean tracksInitialized;
	private boolean tracksSyncedAtStartup;

	private boolean targetServer;
	private boolean serverOverrideEnabled;
	private boolean policyEnabled;
	private String policyReason = "尚未连接服务器";
	private String serverIdentity = "";
	private Boolean lastPolicyEnabled;

	private long tickCounter;
	private long lastErrorTick = Long.MIN_VALUE;
	private boolean triggerRequested;
	private String pendingTrigger = "";
	private long lastKillTick = -1;
	private String lastKillLabel = "";
	private String lastBlockedReason = "";

	public HitSpeakerEngine(Minecraft mc) {
		this.mc = mc;
		this.music = new MusicController(mc);
		killDetector.reload(ConfigManager.get());
	}

	public void tick() {
		try {
			tickInternal();
		} catch (Throwable t) {
			if (tickCounter - lastErrorTick > 200) {
				lastErrorTick = tickCounter;
				DebugLogger.error("主循环异常，已跳过本 tick", t);
			}
			if (music.isPlaying()) {
				music.stop("主循环异常");
			}
		}
	}

	private void tickInternal() {
		tickCounter++;
		if (!tracksInitialized) {
			tracksInitialized = true;
			trackManager.refresh(mc);
		}
		heldItemTracker.tick(mc, tickCounter);
		attackTracker.prune(tickCounter);
		handleConnection();

		if (mc.level == null || mc.player == null) {
			if (inWorld) {
				inWorld = false;
				if (music.isPlaying()) {
					music.stop("离开世界");
				}
			}
			lastLevel = null;
			lastDimension = null;
			triggerRequested = false;
			return;
		}

		boolean levelChanged = mc.level != lastLevel;
		Object dimension = mc.level.dimension();
		boolean dimensionChanged = lastDimension != null && !dimension.equals(lastDimension);
		if (!inWorld) {
			inWorld = true;
			lastLevel = mc.level;
			lastDimension = dimension;
			JsonObject data = new JsonObject();
			data.addProperty("dimension", mc.level.dimension().identifier().toString());
			DebugLogger.event("world_enter", "进入世界", data);
		} else if (levelChanged || dimensionChanged) {
			lastLevel = mc.level;
			lastDimension = dimension;
			if (music.isPlaying()) {
				music.stop(levelChanged ? "世界切换" : "维度切换");
			}
			triggerRequested = false;
		}

		updatePolicy();
		HitSpeakerConfig cfg = ConfigManager.get();

		// 更高优先级模组正在播放时，本模组让位
		int otherPriority = priorityArbiter.otherActivePriority();
		if (music.isPlaying() && otherPriority > cfg.priority) {
			music.stop("更高优先级音乐正在播放（对方优先级 " + otherPriority + "）");
		}

		if (!policyEnabled) {
			lastPolicyEnabled = false;
			triggerRequested = false;
			if (music.isPlaying()) {
				music.stop("自动关闭：" + policyReason);
			}
			return;
		}
		if (!Boolean.TRUE.equals(lastPolicyEnabled)) {
			lastPolicyEnabled = true;
			DebugLogger.info("进入适配环境：" + policyReason);
		}

		if (!ConfigManager.state().globalEnabled || !ConfigManager.state().manualMusicEnabled) {
			triggerRequested = false;
			if (music.isPlaying()) {
				music.stop(!ConfigManager.state().globalEnabled ? "全局功能已关闭" : "手动音乐开关已关闭");
			}
			return;
		}

		if (!triggerRequested) {
			return;
		}
		triggerRequested = false;
		String reason = pendingTrigger;
		pendingTrigger = "";
		if (music.isPlaying()) {
			lastBlockedReason = "音乐播放中，忽略新的击杀";
			DebugLogger.event("kill_ignored_while_playing", lastBlockedReason);
			return;
		}
		otherPriority = priorityArbiter.otherActivePriority();
		if (otherPriority >= cfg.priority && otherPriority >= 0) {
			lastBlockedReason = "优先级低于正在播放的音乐模组（对方 " + otherPriority + "，本模组 " + cfg.priority + "）";
			DebugLogger.event("priority_blocked", lastBlockedReason);
			return;
		}
		if (mc.options.getFinalSoundSourceVolume(SoundSource.RECORDS) <= 0.0001F) {
			lastBlockedReason = "音符盒音量为 0";
			DebugLogger.event("music_skipped", "音符盒音量为 0，击杀音乐未开始");
			return;
		}
		TrackOption chosen = music.startRandom(trackManager.options(), reason);
		if (chosen != null) {
			lastBlockedReason = "";
			priorityArbiter.publish(cfg.priority, true);
		}
	}

	private void handleConnection() {
		ClientPacketListener connection = mc.getConnection();
		if (connection == lastConnection) {
			return;
		}
		if (lastConnection != null) {
			DebugLogger.event("server_leave", "断开服务器连接", serverData());
			if (music.isPlaying()) {
				music.stop("断开连接或切换服务器");
			}
		}
		triggerRequested = false;
		heldItemTracker.clear();
		attackTracker.clear();
		serverOverrideEnabled = false;
		lastPolicyEnabled = null;
		policyEnabled = false;
		targetServer = false;
		policyReason = "正在判定服务器";
		serverIdentity = "";
		lastLevel = null;
		lastDimension = null;
		inWorld = false;
		lastConnection = connection;
		if (connection != null) {
			DebugLogger.event("server_join", "连接到服务器", serverData());
		}
	}

	private void updatePolicy() {
		HitSpeakerConfig cfg = ConfigManager.get();
		ServerData server = mc.getCurrentServer();
		String host = server == null ? "" : normalizeHost(server.ip);
		String brand = mc.getConnection() == null ? "" : String.valueOf(mc.getConnection().serverBrand());
		if (brand == null || "null".equals(brand)) {
			brand = "";
		}
		brand = brand.trim();
		boolean hostMatch = matchesHost(host, cfg.targetServerHosts);
		boolean brandMatch = matchesBrand(brand, cfg.targetServerBrands);
		boolean target = hostMatch || brandMatch;
		boolean enabled = target || serverOverrideEnabled;
		String reason;
		if (target) {
			reason = "适配服务器（mcbi.top / SunWorld）";
		} else if (serverOverrideEnabled) {
			reason = "非适配服务器，已手动强制启用";
		} else {
			reason = "非适配服务器，已自动关闭";
		}
		if (enabled != policyEnabled || !reason.equals(policyReason)) {
			JsonObject data = new JsonObject();
			data.addProperty("targetServer", target);
			data.addProperty("hostMatch", hostMatch);
			data.addProperty("brandMatch", brandMatch);
			data.addProperty("override", serverOverrideEnabled);
			data.addProperty("enabled", enabled);
			data.addProperty("reason", reason);
			DebugLogger.event("server_policy", reason, data);
			if (enabled != policyEnabled) {
				DebugLogger.info("服务器适配状态：" + reason);
			}
		}
		targetServer = target;
		policyEnabled = enabled;
		policyReason = reason;
		serverIdentity = "host=" + host + ", brand=" + brand;
	}

	private static String normalizeHost(String raw) {
		if (raw == null) {
			return "";
		}
		String host = raw.trim().toLowerCase(Locale.ROOT);
		if (host.startsWith("[")) {
			int end = host.indexOf(']');
			return end > 0 ? host.substring(1, end) : host;
		}
		int colon = host.indexOf(':');
		if (colon >= 0 && colon == host.lastIndexOf(':')) {
			host = host.substring(0, colon);
		}
		return host;
	}

	private static boolean matchesHost(String host, List<String> targets) {
		if (host.isEmpty()) {
			return false;
		}
		for (String raw : targets) {
			String target = normalizeHost(raw);
			if (target.isEmpty()) {
				continue;
			}
			if (target.startsWith("*.")) {
				target = target.substring(2);
				if (host.endsWith("." + target)) {
					return true;
				}
			} else if (host.equals(target) || host.endsWith("." + target)) {
				return true;
			}
		}
		return false;
	}

	private static boolean matchesBrand(String brand, List<String> targets) {
		if (brand.isEmpty()) {
			return false;
		}
		for (String target : targets) {
			if (target != null && brand.equalsIgnoreCase(target.trim())) {
				return true;
			}
		}
		return false;
	}

	private JsonObject serverData() {
		JsonObject data = new JsonObject();
		ServerData server = mc.getCurrentServer();
		if (server != null) {
			data.addProperty("name", server.name);
			data.addProperty("ip", server.ip);
			data.addProperty("type", server.type() == null ? "" : server.type().name());
		} else {
			data.addProperty("name", "单人/局域网");
			data.addProperty("ip", "");
		}
		if (mc.getConnection() != null) {
			data.addProperty("brand", String.valueOf(mc.getConnection().serverBrand()));
		}
		return data;
	}

	/** 服务器系统消息（由客户端消息事件调用；玩家聊天不会传进来）。 */
	public void onGameMessage(String text, boolean overlay) {
		if (!policyEnabled || overlay || text == null || text.isEmpty() || mc.player == null) {
			return;
		}
		KillDetector.KillInfo kill = killDetector.detect(mc, text);
		if (kill == null) {
			return;
		}
		lastKillTick = tickCounter;
		lastKillLabel = text;
		boolean selfAlive = !mc.player.isSpectator() && !mc.player.isDeadOrDying();
		HitSpeakerConfig cfg = ConfigManager.get();
		List<HeldItemTracker.Sample> recentHeld = heldItemTracker.recent(tickCounter, 20);

		JsonObject killData = new JsonObject();
		killData.addProperty("line", text);
		killData.addProperty("selfCredited", kill.selfCredited());
		killData.addProperty("teamCredited", kill.teamCredited());
		killData.addProperty("damageType", kill.damageType());
		killData.addProperty("weaponText", kill.weaponText());
		killData.addProperty("selfAlive", selfAlive);
		if (!recentHeld.isEmpty()) {
			HeldItemTracker.Sample held = recentHeld.get(recentHeld.size() - 1);
			killData.addProperty("heldItem", held.id());
			killData.addProperty("heldName", held.name());
		}
		DebugLogger.event("kill_detected", "识别到可能的击杀消息", killData);

		if (!WeaponMatcher.allows(cfg, kill, recentHeld, attackTracker, tickCounter, selfAlive)) {
			DebugLogger.event("kill_filtered", "击杀不符合武器过滤条件，忽略");
			return;
		}
		if (!ConfigManager.state().globalEnabled || !ConfigManager.state().manualMusicEnabled) {
			DebugLogger.event("kill_ignored", "全局或手动音乐开关已关闭，忽略击杀");
			return;
		}
		// 当前曲目还在播放时，新的击杀不重新选曲、不重开、不排队
		if (music.isPlaying()) {
			lastBlockedReason = "音乐播放中，忽略新的击杀";
			DebugLogger.event("kill_ignored_while_playing", lastBlockedReason);
			return;
		}
		int otherPriority = priorityArbiter.otherActivePriority();
		if (otherPriority >= cfg.priority && otherPriority >= 0) {
			lastBlockedReason = "优先级低于正在播放的音乐模组（对方 " + otherPriority + "，本模组 " + cfg.priority + "）";
			DebugLogger.event("priority_blocked", lastBlockedReason);
			return;
		}
		pendingTrigger = "击杀触发：" + text;
		triggerRequested = true;
	}

	/**
	 * 客户端攻击回调：只记录本地玩家主手攻击玩家的行为。
	 * 用于给“团队记功”的重锤/长矛击杀增加“两秒内使用过武器并造成伤害”的判断。
	 */
	public void onAttackEntity(InteractionHand hand, Entity target) {
		if (mc.player == null || hand != InteractionHand.MAIN_HAND || !(target instanceof Player victim) || victim == mc.player) {
			return;
		}
		ItemStack stack = mc.player.getMainHandItem();
		String itemId = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
		String itemName = stack.getHoverName().getString();
		attackTracker.record(victim.getScoreboardName(), itemId, itemName, tickCounter);

		JsonObject data = new JsonObject();
		data.addProperty("victim", victim.getScoreboardName());
		data.addProperty("item", itemId);
		data.addProperty("itemName", itemName);
		data.addProperty("tick", tickCounter);
		DebugLogger.event("attack_damage", "本地玩家攻击了玩家", data);
	}

	// ===== 控制 =====

	public void setGlobalEnabled(boolean enabled) {
		ConfigManager.state().globalEnabled = enabled;
		ConfigManager.saveState();
		JsonObject data = new JsonObject();
		data.addProperty("enabled", enabled);
		DebugLogger.event("global_toggle", "全局功能已" + (enabled ? "开启" : "关闭"), data);
		if (!enabled) {
			triggerRequested = false;
			music.stop("全局功能已关闭");
		}
	}

	public String handleManualKey() {
		if (targetServer) {
			boolean enabled = toggleManualMusic();
			String suffix = !policyEnabled ? "（当前未满足服务器适配，自动待机）" : (!globalEnabled() ? "（全局功能已关闭）" : "");
			return "【打到音响了】音乐手动开关：" + (enabled ? "开启" : "关闭") + suffix;
		}
		serverOverrideEnabled = !serverOverrideEnabled;
		if (serverOverrideEnabled) {
			if (!ConfigManager.state().manualMusicEnabled) {
				ConfigManager.state().manualMusicEnabled = true;
				ConfigManager.saveState();
			}
		} else {
			triggerRequested = false;
			music.stop("关闭非适配服务器手动启用");
		}
		JsonObject data = new JsonObject();
		data.addProperty("enabled", serverOverrideEnabled);
		DebugLogger.event("server_override", "非适配服务器手动启用：" + (serverOverrideEnabled ? "开启" : "关闭"), data);
		DebugLogger.info("非适配服务器手动启用：" + (serverOverrideEnabled ? "开启" : "关闭"));
		String suffix = !globalEnabled() ? "（全局功能已关闭）" : "";
		return serverOverrideEnabled
				? "【打到音响了】非适配服务器：已手动强制启用" + suffix
				: "【打到音响了】非适配服务器：已关闭手动启用，恢复自动关闭";
	}

	private boolean toggleManualMusic() {
		boolean enabled = !ConfigManager.state().manualMusicEnabled;
		ConfigManager.state().manualMusicEnabled = enabled;
		ConfigManager.saveState();
		JsonObject data = new JsonObject();
		data.addProperty("enabled", enabled);
		DebugLogger.event("manual_toggle", "手动音乐开关：" + (enabled ? "开启" : "关闭"), data);
		if (!enabled) {
			triggerRequested = false;
			music.stop("手动关闭音乐");
		}
		return enabled;
	}

	public void reloadConfig() {
		ConfigManager.reload();
		HitSpeakerConfig cfg = ConfigManager.get();
		killDetector.reload(cfg);
		trackManager.refresh(mc);
		if (music.isPlaying()) {
			music.stop("配置已重载");
		}
		triggerRequested = false;
		tracksInitialized = true;
		lastPolicyEnabled = null;
		DebugLogger.info("配置与曲目已重载");
		DebugLogger.event("config_reload", "配置与曲目已重载");
	}

	public void publishPriority() {
		priorityArbiter.publish(ConfigManager.get().priority, music.isPlaying());
	}

	// ===== 只读状态 =====

	public boolean policyEnabled() {
		return policyEnabled;
	}

	public String policyReason() {
		return policyReason;
	}

	public boolean targetServer() {
		return targetServer;
	}

	public boolean serverOverrideEnabled() {
		return serverOverrideEnabled;
	}

	public boolean globalEnabled() {
		return ConfigManager.state().globalEnabled;
	}

	public boolean manualMusicEnabled() {
		return ConfigManager.state().manualMusicEnabled;
	}

	public int otherMusicPriority() {
		return priorityArbiter.otherActivePriority();
	}

	public MusicController music() {
		return music;
	}

	public TrackManager trackManager() {
		return trackManager;
	}

	public KillDetector killDetector() {
		return killDetector;
	}

	public HeldItemTracker heldItemTracker() {
		return heldItemTracker;
	}

	public AttackTracker attackTracker() {
		return attackTracker;
	}

	public boolean inWorld() {
		return inWorld;
	}

	public long tickCounter() {
		return tickCounter;
	}

	public String lastKillLabel() {
		return lastKillLabel;
	}

	public long lastKillTick() {
		return lastKillTick;
	}

	public String lastBlockedReason() {
		return lastBlockedReason;
	}

	public String policyNote() {
		if (policyEnabled) {
			return "";
		}
		if (targetServer) {
			return "当前自动待机：" + policyReason + "。";
		}
		return "当前非适配服务器，已自动关闭；按手动键可临时强制启用。";
	}

	public String statusText() {
		StringBuilder sb = new StringBuilder();
		sb.append("【打到音响了】版本 ").append(BuildInfo.version()).append(BuildInfo.isDev() ? "（开发版）" : "（发布版）").append('\n');
		sb.append("全局功能：").append(globalEnabled() ? "开启" : "关闭");
		sb.append("；手动音乐开关：").append(manualMusicEnabled() ? "开启" : "关闭");
		sb.append("；当前音乐：").append(music.isPlaying() ? "播放中" : "未播放").append('\n');
		sb.append("音乐优先级：").append(ConfigManager.get().priority).append("；另一音乐模组活动优先级：")
				.append(otherMusicPriority() < 0 ? "无" : otherMusicPriority()).append((char) 10);
		sb.append("服务器适配：").append(policyReason);
		sb.append("；目标服务器：").append(targetServer ? "是" : "否");
		if (!targetServer) {
			sb.append("；手动强制启用：").append(serverOverrideEnabled ? "开启" : "关闭");
		}
		sb.append('\n');
		if (!serverIdentity.isEmpty()) {
			sb.append("服务器识别：").append(serverIdentity).append('\n');
		}
		sb.append("运行状态：").append(policyEnabled ? "自动工作" : "自动关闭/待机").append('\n');

		HitSpeakerConfig cfg = ConfigManager.get();
		sb.append("武器过滤：").append(cfg.weaponFilterEnabled ? "开启" : "关闭");
		sb.append("；允许武器：").append(String.join(", ", cfg.allowedWeapons)).append('\n');
		sb.append("曲目（").append(trackManager.options().size()).append(" 首）：");
		for (int i = 0; i < trackManager.options().size(); i++) {
			TrackOption option = trackManager.options().get(i);
			if (i > 0) {
				sb.append("、");
			}
			sb.append(option.label()).append(option.builtin() ? "(内置)" : "(自定义)");
		}
		sb.append('\n');
		sb.append("曲目资源包：").append(TrackPack.isApplied() ? "已启用" : "未启用").append('\n');
		sb.append("音符盒音量：").append(music.volumeText()).append('\n');
		String team = killDetector.currentTeamLabel(mc);
		sb.append("当前队伍标签：").append(team == null ? "无" : team);
		HeldItemTracker.Sample held = heldItemTracker.current();
		sb.append("；主手物品：").append(held == null ? "无" : held.name() + " (" + held.id() + ")").append('\n');
		if (!lastBlockedReason.isEmpty()) {
			sb.append("最近未播放原因：").append(lastBlockedReason).append('\n');
		}
		if (BuildInfo.isDev()) {
			sb.append("调试采集：").append(policyEnabled ? "开启" : "已暂停（自动关闭）");
			sb.append("；日志目录：").append(DebugLogger.textLogPath() == null ? "未创建" : DebugLogger.textLogPath().getParent());
		} else {
			sb.append("调试采集：发布版已禁用");
		}
		return sb.toString();
	}
}
