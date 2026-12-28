package com.senmo.hitspeaker.integration;

import java.util.concurrent.atomic.AtomicInteger;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ObjectShare;

/** 与 AutoRainlove 通过 ObjectShare 共享当前播放优先级；-1 表示未播放。 */
public final class PriorityArbiter {
	public static final String AUTORAINLOVE_KEY = "autorainlove:active_priority";
	public static final String HITSPEAKER_KEY = "hitspeaker:active_priority";

	private final String otherKey;
	private AtomicInteger ownActive = new AtomicInteger(-1);

	public PriorityArbiter(String ownKey, String otherKey) {
		this.otherKey = otherKey;
		ObjectShare share = FabricLoader.getInstance().getObjectShare();
		Object previous = share.putIfAbsent(ownKey, ownActive);
		if (previous instanceof AtomicInteger existing) {
			ownActive = existing;
		}
	}

	public int otherActivePriority() {
		Object value = FabricLoader.getInstance().getObjectShare().get(otherKey);
		return value instanceof AtomicInteger active ? active.get() : -1;
	}

	public void publish(int priority, boolean active) {
		ownActive.set(active ? Math.max(0, priority) : -1);
	}
}
