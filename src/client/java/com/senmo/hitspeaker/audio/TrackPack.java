package com.senmo.hitspeaker.audio;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.senmo.hitspeaker.debug.DebugLogger;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.metadata.pack.PackFormat;
import net.minecraft.server.packs.repository.PackRepository;

/**
 * 把配置中合法的自定义 OGG 复制到一个自动启用的资源包，每个曲目生成独立音效事件。
 * 内置曲目在模组 jar 里，命名空间 hitspeaker；自定义曲目使用 hitspeakercustom:track_&lt;序号&gt;。
 */
public final class TrackPack {
	public static final String CUSTOM_NAMESPACE = "hitspeakercustom";
	private static final String PACK_FOLDER = "hitspeaker_custom";
	private static final String PACK_ID = "file/" + PACK_FOLDER;
	private static final String MARKER_FILE = ".hitspeaker-tracks";
	private static final String SCHEMA = "tracks1";
	private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

	private static boolean applied;

	private TrackPack() {
	}

	public static boolean isApplied() {
		return applied;
	}

	public static Identifier customEvent(int index) {
		return Identifier.fromNamespaceAndPath(CUSTOM_NAMESPACE, "track_" + index);
	}

	public static synchronized boolean sync(Minecraft mc, List<Path> sources) {
		if (mc == null || mc.getResourcePackRepository() == null) {
			return false;
		}
		PackRepository repository = mc.getResourcePackRepository();
		if (sources.isEmpty()) {
			if (repository.getSelectedIds().contains(PACK_ID)) {
				repository.removePack(PACK_ID);
			}
			if (mc.options.resourcePacks.remove(PACK_ID)) {
				mc.options.save();
			}
			applied = false;
			return false;
		}

		Path packDir = mc.gameDirectory.toPath().resolve("resourcepacks").resolve(PACK_FOLDER);
		boolean regenerated;
		try {
			regenerated = ensurePackFiles(packDir, sources);
		} catch (IOException e) {
			DebugLogger.warn("生成自定义曲目资源包失败：" + e.getMessage());
			applied = false;
			return false;
		}

		repository.reload();
		if (!repository.isAvailable(PACK_ID)) {
			DebugLogger.warn("自定义曲目资源包未被游戏识别，暂时使用内置曲");
			applied = false;
			return false;
		}
		boolean newlySelected = false;
		if (!repository.getSelectedIds().contains(PACK_ID)) {
			newlySelected = repository.addPack(PACK_ID);
		}
		if (!mc.options.resourcePacks.contains(PACK_ID)) {
			mc.options.resourcePacks.add(PACK_ID);
			mc.options.save();
		}
		applied = true;
		if (newlySelected || regenerated) {
			DebugLogger.info("自定义曲目资源包已更新（" + sources.size() + " 首），正在重载资源包");
			mc.reloadResourcePacks();
			JsonObject data = new JsonObject();
			data.addProperty("count", sources.size());
			data.addProperty("regenerated", regenerated);
			data.addProperty("newlySelected", newlySelected);
			DebugLogger.event("track_pack_reload", "自定义曲目资源包已更新", data);
		}
		return true;
	}

	public static Path resolveCustomTrack(String configured) {
		if (configured == null || configured.isBlank()) {
			return null;
		}
		try {
			Path path = Paths.get(configured);
			if (!Files.isRegularFile(path)) {
				DebugLogger.warn("曲目文件不存在，已跳过：" + configured);
				return null;
			}
			if (!configured.toLowerCase(java.util.Locale.ROOT).endsWith(".ogg")) {
				DebugLogger.warn("曲目文件只支持 OGG Vorbis（扩展名 .ogg），已跳过：" + configured);
				return null;
			}
			try (InputStream in = Files.newInputStream(path)) {
				byte[] header = in.readNBytes(4);
				if (header.length < 4 || header[0] != 'O' || header[1] != 'g' || header[2] != 'g' || header[3] != 'S') {
					DebugLogger.warn("曲目文件不是有效的 OGG，已跳过：" + configured);
					return null;
				}
			}
			return path.toAbsolutePath().normalize();
		} catch (Exception e) {
			DebugLogger.warn("曲目路径无效，已跳过：" + configured + "；" + e.getMessage());
			return null;
		}
	}

	private static boolean ensurePackFiles(Path packDir, List<Path> sources) throws IOException {
		PackFormat format = SharedConstants.getCurrentVersion().packVersion(PackType.CLIENT_RESOURCES);
		StringBuilder markerBuilder = new StringBuilder(SCHEMA).append('|').append(format.major());
		for (Path source : sources) {
			markerBuilder.append('|').append(source).append('|').append(Files.size(source)).append('|')
					.append(Files.getLastModifiedTime(source).toMillis());
		}
		String marker = markerBuilder.toString();
		Path markerFile = packDir.resolve(MARKER_FILE);
		boolean filesOk = Files.isRegularFile(packDir.resolve("pack.mcmeta"))
				&& Files.isRegularFile(packDir.resolve("assets").resolve(CUSTOM_NAMESPACE).resolve("sounds.json"));
		if (filesOk && Files.isRegularFile(markerFile)) {
			for (int i = 0; i < sources.size(); i++) {
				if (!Files.isRegularFile(trackPath(packDir, i))) {
					filesOk = false;
					break;
				}
			}
			if (filesOk && marker.equals(Files.readString(markerFile, StandardCharsets.UTF_8).trim())) {
				return false;
			}
		}

		Path soundsFile = packDir.resolve("assets").resolve(CUSTOM_NAMESPACE).resolve("sounds.json");
		Path metaFile = packDir.resolve("pack.mcmeta");
		Files.createDirectories(soundsFile.getParent());
		JsonObject sounds = new JsonObject();
		for (int i = 0; i < sources.size(); i++) {
			JsonObject event = new JsonObject();
			event.addProperty("subtitle", "subtitles.hitspeaker.kill");
			JsonArray list = new JsonArray();
			JsonObject sound = new JsonObject();
			sound.addProperty("name", CUSTOM_NAMESPACE + ":track_" + i);
			sound.addProperty("stream", false);
			list.add(sound);
			event.add("sounds", list);
			sounds.add("track_" + i, event);
		}
		Files.writeString(soundsFile, GSON.toJson(sounds), StandardCharsets.UTF_8);
		Files.writeString(metaFile, """
				{
				  "pack": {
				    "pack_format": %d,
				    "min_format": %d,
				    "max_format": %d,
				    "description": "打到音响了：自定义击杀音乐"
				  }
				}
				""".formatted(format.major(), format.major(), format.major()), StandardCharsets.UTF_8);

		for (int i = 0; i < sources.size(); i++) {
			Path target = trackPath(packDir, i);
			Files.createDirectories(target.getParent());
			Path temp = target.resolveSibling("track_" + i + ".ogg.tmp");
			Files.copy(sources.get(i), temp, StandardCopyOption.REPLACE_EXISTING);
			try {
				Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			} catch (IOException atomicUnsupported) {
				Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
			}
		}
		Files.writeString(markerFile, marker, StandardCharsets.UTF_8);
		return true;
	}

	private static Path trackPath(Path packDir, int index) {
		return packDir.resolve("assets").resolve(CUSTOM_NAMESPACE).resolve("sounds").resolve("track_" + index + ".ogg");
	}
}
