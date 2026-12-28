package com.senmo.hitspeaker.logic;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;

/** 记录最近一段时间的物品栏主手物品，用于判断“用某物品击杀”的过滤条件。 */
public final class HeldItemTracker {
	public record Sample(String id, String name, long tick) {
	}

	private static final int MEMORY_TICKS = 40;
	private final Deque<Sample> samples = new ArrayDeque<>();

	public void tick(Minecraft mc, long tickCounter) {
		if (mc.player == null) {
			samples.clear();
			return;
		}
		ItemStack stack = mc.player.getMainHandItem();
		String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
		String name = stack.getHoverName().getString();
		samples.addLast(new Sample(id, name, tickCounter));
		while (!samples.isEmpty() && tickCounter - samples.peekFirst().tick() > MEMORY_TICKS) {
			samples.removeFirst();
		}
	}

	public List<Sample> recent(long tickCounter, int windowTicks) {
		List<Sample> result = new ArrayList<>();
		for (Sample sample : samples) {
			if (tickCounter - sample.tick() <= windowTicks) {
				result.add(sample);
			}
		}
		return result;
	}

	public Sample current() {
		return samples.peekLast();
	}

	public void clear() {
		samples.clear();
	}
}
