package com.senmo.hitspeaker.audio;

import com.google.gson.JsonObject;
import com.senmo.hitspeaker.debug.DebugLogger;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

/** 解析配置里的曲目列表、生成自定义曲目资源包并维护可选项。 */
public final class TrackManager {
	public static final Identifier BUILTIN_EVENT = Identifier.fromNamespaceAndPath("hitspeaker", "default");

	private List<TrackOption> options = List.of();

	public void refresh(Minecraft mc) {
		var cfg = com.senmo.hitspeaker.config.ConfigManager.get();
		List<TrackOption> next = new ArrayList<>();
		List<Path> customPaths = new ArrayList<>();
		for (String raw : cfg.tracks) {
			if (raw == null) {
				continue;
			}
			String entry = raw.trim();
			if (entry.isEmpty()) {
				continue;
			}
			if (entry.equalsIgnoreCase("builtin") || entry.equals("内置") || entry.equals("默认")) {
				next.add(new TrackOption(BUILTIN_EVENT, "内置默认曲", true, "builtin"));
				continue;
			}
			Path path = TrackPack.resolveCustomTrack(entry);
			if (path == null) {
				continue;
			}
			int index = customPaths.size();
			customPaths.add(path);
			next.add(new TrackOption(TrackPack.customEvent(index), path.getFileName().toString(), false, path.toString()));
		}

		boolean packApplied = TrackPack.sync(mc, customPaths);
		if (next.isEmpty()) {
			DebugLogger.warn("曲目列表为空或全部无效，回退到内置默认曲");
			next.add(new TrackOption(BUILTIN_EVENT, "内置默认曲", true, "builtin"));
		}
		options = List.copyOf(next);

		JsonObject data = new JsonObject();
		data.addProperty("configured", cfg.tracks.size());
		data.addProperty("valid", options.size());
		data.addProperty("custom", customPaths.size());
		data.addProperty("packApplied", packApplied);
		DebugLogger.event("tracks_loaded", "已解析曲目列表：" + options.size() + " 首可用", data);
	}

	public List<TrackOption> options() {
		return options;
	}
}
