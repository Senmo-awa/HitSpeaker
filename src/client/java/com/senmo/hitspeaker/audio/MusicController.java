package com.senmo.hitspeaker.audio;

import com.google.gson.JsonObject;
import com.senmo.hitspeaker.config.ConfigManager;
import com.senmo.hitspeaker.debug.DebugLogger;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.SoundEngine;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/** 负责击杀音乐的开始/停止与随机选曲。 */
public final class MusicController {
	private final Minecraft mc;
	private final Random random = new Random();
	private KillSoundInstance current;
	private String lastEventId = "";
	private long startCount;

	public MusicController(Minecraft mc) {
		this.mc = mc;
	}

	public boolean isPlaying() {
		return current != null && mc.getSoundManager().isActive(current);
	}

	/** 从所有当前可用曲目中随机选一首播放；成功返回选项，否则 null。 */
	public TrackOption startRandom(List<TrackOption> options, String reason) {
		if (mc.getSoundManager() == null) {
			return null;
		}
		if (current != null) {
			stopInternal();
		}
		List<TrackOption> available = new ArrayList<>();
		for (TrackOption option : options) {
			if (mc.getSoundManager().getSoundEvent(option.eventId()) != null) {
				available.add(option);
			}
		}
		if (available.isEmpty()) {
			// 资源包刚重载完时自定义曲目可能暂不可用；内置曲始终作为兜底
			if (mc.getSoundManager().getSoundEvent(TrackManager.BUILTIN_EVENT) != null) {
				available.add(new TrackOption(TrackManager.BUILTIN_EVENT, "内置默认曲", true, "builtin"));
			} else {
				DebugLogger.event("music_failed", "没有可用的音效事件，无法播放");
				return null;
			}
		}

		TrackOption choice = available.get(random.nextInt(available.size()));
		if (available.size() > 1 && choice.eventId().toString().equals(lastEventId)) {
			List<TrackOption> others = new ArrayList<>(available);
			others.removeIf(option -> option.eventId().toString().equals(lastEventId));
			choice = others.get(random.nextInt(others.size()));
		}

		SoundEvent soundEvent = SoundEvent.createVariableRangeEvent(choice.eventId());
		KillSoundInstance instance = new KillSoundInstance(soundEvent);
		SoundEngine.PlayResult result = mc.getSoundManager().play(instance);
		if (result == SoundEngine.PlayResult.NOT_STARTED) {
			JsonObject data = new JsonObject();
			data.addProperty("event", choice.eventId().toString());
			data.addProperty("reason", reason);
			DebugLogger.event("music_failed", "音效未能启动（音量为 0 或资源未就绪）", data);
			return null;
		}
		current = instance;
		lastEventId = choice.eventId().toString();
		startCount++;
		JsonObject data = new JsonObject();
		data.addProperty("event", choice.eventId().toString());
		data.addProperty("track", choice.label());
		data.addProperty("builtin", choice.builtin());
		data.addProperty("reason", reason);
		data.addProperty("startCount", startCount);
		data.addProperty("noteBlockVolume", mc.options.getFinalSoundSourceVolume(SoundSource.RECORDS));
		DebugLogger.event("music_start", "开始播放击杀音乐：" + choice.label(), data);
		DebugLogger.info("开始播放击杀音乐：" + choice.label() + "（" + reason + "）");
		return choice;
	}

	public boolean stop(String reason) {
		if (current == null) {
			return false;
		}
		stopInternal();
		DebugLogger.event("music_stop", "停止击杀音乐：" + reason);
		DebugLogger.info("停止击杀音乐：" + reason);
		return true;
	}

	private void stopInternal() {
		KillSoundInstance instance = current;
		current = null;
		if (mc.getSoundManager() != null) {
			mc.getSoundManager().stop(instance);
		}
	}

	public String volumeText() {
		if (mc.options == null) {
			return "未知";
		}
		return "音符盒音量 " + percent(mc.options.getFinalSoundSourceVolume(SoundSource.RECORDS))
				+ "（主音量 " + percent(mc.options.getSoundSourceVolume(SoundSource.MASTER)) + "）";
	}

	public static String percent(float value) {
		return Math.round(value * 100.0F) + "%";
	}
}
