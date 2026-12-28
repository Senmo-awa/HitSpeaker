package com.senmo.hitspeaker.logic;

import com.senmo.hitspeaker.config.HitSpeakerConfig;
import java.util.List;
import java.util.Locale;

/** 判断一次击杀是否符合武器过滤条件；团队记功的武器击杀还需要 2 秒内用对应武器命中过该受害者。 */
public final class WeaponMatcher {
	private WeaponMatcher() {
	}

	public static boolean allows(HitSpeakerConfig cfg, KillDetector.KillInfo kill, List<HeldItemTracker.Sample> recentHeld,
			AttackTracker attacks, long nowTick, boolean selfAlive) {
		if (!cfg.weaponFilterEnabled) {
			if (kill.selfCredited()) {
				return true;
			}
			// 团队记功（重锤/长矛）不是自己名字记功：必须最近 2 秒内用对应武器命中过该受害者
			return kill.teamCredited() && selfAlive && !kill.weaponText().isEmpty()
					&& attacks.findAttackOn(kill.victim(), kill.weaponText(), nowTick) != null;
		}

		if (cfg.allowedWeapons.isEmpty()) {
			return false;
		}
		if (kill.teamCredited() && !selfAlive) {
			return false;
		}

		if (kill.teamCredited()) {
			for (String entry : cfg.allowedWeapons) {
				if (entry == null || entry.isBlank()) {
					continue;
				}
				String allowed = entry.trim();
				if (!entryMatchesText(allowed, kill.weaponText())) {
					continue;
				}
				if (attacks.findAttackOn(kill.victim(), allowed, nowTick) != null) {
					return true;
				}
			}
			return false;
		}

		String damage = kill.damageType();
		boolean environmental = isEnvironmental(damage);
		for (String entry : cfg.allowedWeapons) {
			if (entry == null || entry.isBlank()) {
				continue;
			}
			String allowed = entry.trim();
			if (environmental) {
				if (entryMatchesEnvironmental(allowed, damage)) {
					return true;
				}
				continue;
			}
			boolean messageMatches = !kill.weaponText().isEmpty() && entryMatchesText(allowed, kill.weaponText());
			boolean heldMatches = recentHeld.stream().anyMatch(sample -> entryMatchesHeld(allowed, sample));
			if (messageMatches || heldMatches) {
				return true;
			}
		}
		return false;
	}

	private static boolean isEnvironmental(String damage) {
		return damage.equals("虚空") || damage.equals("悬崖") || damage.equals("断线");
	}

	private static boolean entryMatchesEnvironmental(String allowed, String damage) {
		String lower = allowed.toLowerCase(Locale.ROOT);
		return switch (damage) {
			case "虚空" -> allowed.contains("虚空") || lower.contains("void");
			case "悬崖" -> allowed.contains("悬崖") || lower.contains("cliff");
			case "断线" -> allowed.contains("断线") || allowed.contains("退出") || lower.contains("disconnect");
			default -> false;
		};
	}

	private static boolean entryMatchesText(String entry, String text) {
		if (text == null || text.isEmpty()) {
			return false;
		}
		if (entry.contains(":")) {
			for (String alias : aliasesForId(entry)) {
				if (text.contains(alias)) {
					return true;
				}
			}
			return false;
		}
		return text.contains(entry);
	}

	private static boolean entryMatchesHeld(String entry, HeldItemTracker.Sample sample) {
		return entryMatchesItem(entry, sample.id(), sample.name());
	}

	/**
	 * 判断物品（id 或显示名）是否匹配配置项。itemId 形如 minecraft:mace；itemName 为客户端显示名。
	 * 物品 id 配置走精确 id 比较；中文/英文武器名走已知类别或显示名包含。
	 */
	public static boolean entryMatchesItem(String entry, String itemId, String itemName) {
		if (entry == null || entry.isBlank() || itemId == null || itemName == null) {
			return false;
		}
		String cleanEntry = entry.trim();
		String lowerEntry = cleanEntry.toLowerCase(Locale.ROOT);
		String id = itemId.toLowerCase(Locale.ROOT);
		String name = itemName;
		String lowerName = name.toLowerCase(Locale.ROOT);
		if (cleanEntry.contains(":")) {
			return id.equals(lowerEntry);
		}
		return switch (lowerEntry) {
			case "重锤", "锤", "锤子", "mace" -> id.equals("minecraft:mace") || name.contains("重锤") || name.contains("锤") || lowerName.contains("mace");
			case "长矛", "矛", "spear" -> id.contains("spear") || name.contains("矛") || lowerName.contains("spear");
			case "三叉戟", "trident" -> id.equals("minecraft:trident") || name.contains("三叉戟") || lowerName.contains("trident");
			case "弓", "bow" -> id.equals("minecraft:bow") || name.contains("弓") || lowerName.contains("bow");
			case "弩", "crossbow" -> id.equals("minecraft:crossbow") || name.contains("弩") || lowerName.contains("crossbow");
			case "剑", "sword" -> id.endsWith("_sword") || name.contains("剑") || lowerName.contains("sword");
			case "斧", "axe", "斧头" -> id.endsWith("_axe") || name.contains("斧") || lowerName.contains("axe");
			default -> id.contains(lowerEntry) || name.contains(cleanEntry);
		};
	}

	private static List<String> aliasesForId(String id) {
		String lower = id.toLowerCase(Locale.ROOT);
		if (lower.equals("minecraft:mace")) {
			return List.of("重锤", "锤", "Mace", "mace");
		}
		if (lower.equals("minecraft:trident")) {
			return List.of("三叉戟", "Trident", "trident");
		}
		if (lower.equals("minecraft:bow")) {
			return List.of("弓", "Bow", "bow");
		}
		if (lower.equals("minecraft:crossbow")) {
			return List.of("弩", "Crossbow", "crossbow");
		}
		if (lower.endsWith("_sword")) {
			return List.of("剑", "Sword", "sword");
		}
		if (lower.endsWith("_axe")) {
			return List.of("斧", "Axe", "axe");
		}
		if (lower.contains("spear")) {
			return List.of("长矛", "矛", "Spear", "spear");
		}
		return List.of();
	}
}
