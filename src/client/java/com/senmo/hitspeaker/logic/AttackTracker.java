package com.senmo.hitspeaker.logic;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Locale;

/** 记录本地玩家最近 2 秒内“用某物品攻击某个目标”的事件，用于团队记功击杀的二次确认。 */
public final class AttackTracker {
	public record Attack(String victim, String itemId, String itemName, long tick) {
	}

	public static final int WINDOW_TICKS = 40;
	private final Deque<Attack> attacks = new ArrayDeque<>();

	public void record(String victim, String itemId, String itemName, long tick) {
		attacks.addLast(new Attack(victim, itemId, itemName, tick));
		prune(tick);
	}

	public void prune(long nowTick) {
		while (!attacks.isEmpty() && nowTick - attacks.peekFirst().tick() > WINDOW_TICKS) {
			attacks.removeFirst();
		}
	}

	/** 最近 2 秒内命中过指定受害者、且物品匹配 weaponEntry 的攻击。 */
	public Attack findAttackOn(String victim, String weaponEntry, long nowTick) {
		if (victim == null || victim.isEmpty() || weaponEntry == null || weaponEntry.isBlank()) {
			return null;
		}
		prune(nowTick);
		String target = victim.toLowerCase(Locale.ROOT);
		for (Attack attack : attacks) {
			if (!attack.victim().toLowerCase(Locale.ROOT).equals(target)) {
				continue;
			}
			if (WeaponMatcher.entryMatchesItem(weaponEntry, attack.itemId(), attack.itemName())) {
				return attack;
			}
		}
		return null;
	}

	public List<Attack> recent(long nowTick) {
		prune(nowTick);
		return new ArrayList<>(attacks);
	}

	public void clear() {
		attacks.clear();
	}
}
