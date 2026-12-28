package com.senmo.hitspeaker.config;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 配置与状态管理。配置文件保留注释只读不写，开关状态单独存放。 */
public final class ConfigManager {
	private static final Logger LOGGER = LoggerFactory.getLogger("hitspeaker");
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();

	private static Path configFile;
	private static Path stateFile;
	private static HitSpeakerConfig config = new HitSpeakerConfig();
	private static State state = new State();

	private ConfigManager() {
	}

	public static void init(Path gameDir) {
		Path dir = gameDir.resolve("config");
		configFile = dir.resolve("hitspeaker.jsonc");
		stateFile = dir.resolve("hitspeaker-state.json");
		try {
			Files.createDirectories(dir);
			if (!Files.exists(configFile)) {
				Files.writeString(configFile, renderTemplate(new HitSpeakerConfig()), StandardCharsets.UTF_8);
			}
		} catch (IOException e) {
			LOGGER.warn("[打到音响了] 创建配置目录失败", e);
		}
		reload();
		loadState();
	}

	public static boolean reload() {
		if (configFile == null || !Files.exists(configFile)) {
			config = new HitSpeakerConfig();
			config.normalize();
			return false;
		}
		try {
			String raw = Files.readString(configFile, StandardCharsets.UTF_8);
			HitSpeakerConfig parsed = GSON.fromJson(Jsonc.stripComments(raw), HitSpeakerConfig.class);
			if (parsed == null) {
				throw new IllegalStateException("配置文件内容为空");
			}
			parsed.normalize();
			config = parsed;
			LOGGER.info("[打到音响了] 已加载配置 {}", configFile);
			return true;
		} catch (Exception e) {
			LOGGER.warn("[打到音响了] 配置文件解析失败，本次使用默认值：{}", e.getMessage());
			config = new HitSpeakerConfig();
			config.normalize();
			return false;
		}
	}

	public static HitSpeakerConfig get() {
		return config;
	}

	public static State state() {
		return state;
	}

	public static Path configFile() {
		return configFile;
	}

	public static synchronized void saveState() {
		if (stateFile == null) {
			return;
		}
		try {
			Files.createDirectories(stateFile.getParent());
			Path tmp = stateFile.resolveSibling(stateFile.getFileName() + ".tmp");
			Files.writeString(tmp, GSON.toJson(state), StandardCharsets.UTF_8);
			try {
				Files.move(tmp, stateFile, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			} catch (IOException atomicUnsupported) {
				Files.move(tmp, stateFile, StandardCopyOption.REPLACE_EXISTING);
			}
		} catch (IOException e) {
			LOGGER.warn("[打到音响了] 保存状态失败", e);
		}
	}

	private static void loadState() {
		state = new State();
		if (stateFile == null || !Files.exists(stateFile)) {
			return;
		}
		try {
			State loaded = GSON.fromJson(Files.readString(stateFile, StandardCharsets.UTF_8), State.class);
			if (loaded != null) {
				state = loaded;
			}
		} catch (Exception e) {
			LOGGER.warn("[打到音响了] 状态文件解析失败，使用默认开关：{}", e.getMessage());
			state = new State();
		}
	}

	private static String renderTemplate(HitSpeakerConfig d) {
		String template = """
				{
				  // 配置结构版本（由模组维护）
				  "configVersion": 1,
				  // 音乐优先级：数值越大优先级越高。默认：残局自动播放雨爱=1，打到音响了=0。
				  // 当另一个音乐模组正在以同级或更高优先级播放时，本模组不会触发；更高优先级可接管正在播放的低优先级音乐。
				  "priority": $PRIORITY,

				  // ===== 适配服务器 =====
				  // 主机名：完整相等或以 .目标域名 结尾（mcbi.top 也匹配 *.mcbi.top），不写端口
				  // 目前仅适配 mcbi.top（SunWorld）；其他服务器自动关闭，按手动键可临时强制启用
				  "targetServerHosts": $TARGET_HOSTS,
				  // 服务端 brand（F3 里的服务器品牌，例如 SunWorld），主机名走别名时作为第二重识别
				  "targetServerBrands": $TARGET_BRANDS,

				  // ===== 曲目 =====
				  // 可以写 "builtin" 使用内置默认曲（The Other Side of Paradise DJ 版），
				  // 也可以追加多个 .ogg（OGG Vorbis）绝对路径；没有音乐播放时，击杀随机选一首播放。
				  // 当前曲目播放期间，多次击杀不会重新选曲或从头播放。
				  // 例如：["builtin", "D:/Music/歌1.ogg", "D:/Music/歌2.ogg"]
				  // 只支持 .ogg；无效文件会被跳过，全部无效时回退到内置曲。
				  "tracks": $TRACKS,

				  // ===== 击杀武器过滤 =====
				  // false（默认）：直接记在自己名字下的击杀都会播放；团队记功的重锤/长矛仍需 2 秒内命中过受害者
				  // true：只有 allowedWeapons 里配置的武器击杀才播放（开启后默认只认“重锤”）
				  "weaponFilterEnabled": $WEAPON_FILTER,
				  // 可填中文武器名，也可以填物品 ID（带命名空间）。
				  // 推荐中文：重锤、锤、矛、长矛、弓、剑、斧、三叉戟、虚空、悬崖、断线
				  // 推荐物品 ID：minecraft:mace、minecraft:trident、minecraft:bow、minecraft:iron_sword 等
				  // 说明：该服务器用重锤/长矛击杀时，击杀消息只显示“被红队的重锤粉碎了”，不显示玩家名；
				  // 这类团队记功消息还要求你在场、属于该队伍、且最近 2 秒内用对应武器命中过消息中的受害者，才算你的击杀。
				  "allowedWeapons": $ALLOWED_WEAPONS,

				  // 队伍前缀忽略列表：用于把 [红队] 这类前缀识别为队伍标签，辅助判断团队记功的击杀消息
				  "ignoredPrefixPatterns": $IGNORED_PREFIX_PATTERNS,

				  // ===== 开发版调试（发布版始终忽略并禁用采集）=====
				  "devDataCollection": $DEV_COLLECT,
				  "devSnapshotIntervalTicks": $DEV_SNAPSHOT
				}
				""";
		return template
				.replace("$PRIORITY", String.valueOf(d.priority))
				.replace("$TARGET_HOSTS", GSON.toJson(d.targetServerHosts))
				.replace("$TARGET_BRANDS", GSON.toJson(d.targetServerBrands))
				.replace("$TRACKS", GSON.toJson(d.tracks))
				.replace("$WEAPON_FILTER", String.valueOf(d.weaponFilterEnabled))
				.replace("$ALLOWED_WEAPONS", GSON.toJson(d.allowedWeapons))
				.replace("$IGNORED_PREFIX_PATTERNS", GSON.toJson(d.ignoredPrefixPatterns))
				.replace("$DEV_COLLECT", String.valueOf(d.devDataCollection))
				.replace("$DEV_SNAPSHOT", String.valueOf(d.devSnapshotIntervalTicks));
	}

	public static final class State {
		public boolean globalEnabled = true;
		public boolean manualMusicEnabled = true;
	}
}
