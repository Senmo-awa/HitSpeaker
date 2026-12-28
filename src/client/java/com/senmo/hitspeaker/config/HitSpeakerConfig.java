package com.senmo.hitspeaker.config;

import java.util.ArrayList;
import java.util.List;

/** 打到音响了 配置。 */
public final class HitSpeakerConfig {
	public int configVersion = 1;
	public int priority = 0;

	public List<String> targetServerHosts = new ArrayList<>(List.of("mcbi.top"));
	public List<String> targetServerBrands = new ArrayList<>(List.of("SunWorld"));

	/**
	 * 曲目列表：可以填 "builtin" 使用内置默认曲，也可以填写多个 .ogg 绝对路径。
	 * 当前没有音乐播放时，击杀会从所有可用曲目中随机选择一首；播放期间新的击杀不会重开。
	 */
	public List<String> tracks = new ArrayList<>(List.of("builtin"));

	public boolean weaponFilterEnabled = false;
	public List<String> allowedWeapons = new ArrayList<>(List.of("重锤"));

	/** 队伍前缀兜底时忽略的称号标签，用于识别队伍标签（如 [红队]）来辅助识别团队记功的击杀消息。 */
	public List<String> ignoredPrefixPatterns = new ArrayList<>(List.of(
			"(?i)^\\[(?:VIP|SVIP|MVP\\+{0,2}|管理|管理员|服主|腐竹|称号|会员|月卡|季卡|年卡|永久会员|萌新|大佬|主播|主播认证|Builder|Admin|Moderator|Mod|Owner|Helper|Staff|Donator|Trial)\\]$"
	));

	public boolean devDataCollection = true;
	public int devSnapshotIntervalTicks = 100;

	public void normalize() {
		priority = clamp(priority, 0, 1000);
		targetServerHosts = nonNull(targetServerHosts);
		targetServerBrands = nonNull(targetServerBrands);
		tracks = nonNull(tracks);
		allowedWeapons = nonBlankEntries(nonNull(allowedWeapons));
		ignoredPrefixPatterns = nonNull(ignoredPrefixPatterns);
		devSnapshotIntervalTicks = clamp(devSnapshotIntervalTicks, 20, 1200);
	}

	private static List<String> nonNull(List<String> list) {
		return list == null ? new ArrayList<>() : new ArrayList<>(list);
	}

	private static List<String> nonBlankEntries(List<String> list) {
		List<String> result = new ArrayList<>();
		for (String entry : list) {
			if (entry != null && !entry.trim().isEmpty()) {
				result.add(entry.trim());
			}
		}
		return result;
	}

	private static int clamp(int value, int min, int max) {
		return Math.max(min, Math.min(max, value));
	}
}
