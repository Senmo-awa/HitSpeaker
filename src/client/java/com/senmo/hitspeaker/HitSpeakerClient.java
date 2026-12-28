package com.senmo.hitspeaker;

import com.mojang.blaze3d.platform.InputConstants;
import com.senmo.hitspeaker.command.DadaoCommand;
import com.senmo.hitspeaker.config.ConfigManager;
import com.senmo.hitspeaker.debug.DebugLogger;
import com.senmo.hitspeaker.debug.DevDataCollector;
import com.senmo.hitspeaker.logic.HitSpeakerEngine;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;
import net.minecraft.world.InteractionResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 打到音响了 客户端入口。 */
public final class HitSpeakerClient implements ClientModInitializer {
	public static final String MOD_ID = "hitspeaker";
	public static final String DISPLAY_NAME = "打到音响了";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	private static HitSpeakerEngine engine;
	private static DevDataCollector collector;
	private static KeyMapping manualToggleKey;

	@Override
	public void onInitializeClient() {
		ConfigManager.init(FabricLoader.getInstance().getGameDir());
		DebugLogger.init(FabricLoader.getInstance().getGameDir());
		Minecraft mc = Minecraft.getInstance();
		engine = new HitSpeakerEngine(mc);
		if (BuildInfo.isDev()) {
			collector = new DevDataCollector(mc, engine);
		}
		KeyMapping.Category category = KeyMapping.Category.register(Identifier.fromNamespaceAndPath(MOD_ID, "main"));
		manualToggleKey = KeyBindingHelper.registerKeyBinding(
				new KeyMapping("key.hitspeaker.manual_toggle", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_UNKNOWN, category));
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> DadaoCommand.register(dispatcher));
		registerEvents();
		LOGGER.info("[打到音响了] 打到音响了 {} 初始化完成（{}）", BuildInfo.version(), BuildInfo.isDev() ? "开发版，本地调试采集已启用" : "发布版，不采集数据");
	}

	private static void registerEvents() {
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (manualToggleKey.consumeClick()) {
				String feedback = engine.handleManualKey();
				if (client.player != null) {
					client.player.displayClientMessage(Component.literal(feedback), true);
				}
			}
			engine.tick();
			engine.publishPriority();
			if (collector != null) {
				collector.tick();
			}
		});

		ClientReceiveMessageEvents.CHAT.register((message, signedMessage, sender, params, receptionTimestamp) ->
				handleMessage(message, false, true));
		ClientReceiveMessageEvents.GAME.register((message, overlay) ->
				handleMessage(message, overlay, false));

		// 记录本地玩家 2 秒内的主手攻击，供团队记功的重锤/长矛击杀二次确认
		AttackEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
			if (world.isClientSide() && player == Minecraft.getInstance().player && engine != null) {
				engine.onAttackEntity(hand, entity);
			}
			return InteractionResult.PASS;
		});

		ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
			if (engine != null) {
				engine.music().stop("客户端关闭");
			}
			DebugLogger.close();
		});
	}

	private static void handleMessage(Component message, boolean overlay, boolean playerChat) {
		if (engine != null && !playerChat) {
			engine.onGameMessage(message.getString(), overlay);
		}
		if (collector != null) {
			collector.logChat(message, overlay, playerChat);
		}
	}

	public static HitSpeakerEngine engine() {
		return engine;
	}

	public static DevDataCollector collector() {
		return collector;
	}

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}
}
