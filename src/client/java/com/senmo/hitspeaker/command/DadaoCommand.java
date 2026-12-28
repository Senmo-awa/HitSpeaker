package com.senmo.hitspeaker.command;

import com.mojang.brigadier.CommandDispatcher;
import com.senmo.hitspeaker.HitSpeakerClient;
import com.senmo.hitspeaker.config.ConfigManager;
import com.senmo.hitspeaker.debug.DebugLogger;
import com.senmo.hitspeaker.debug.DevDataCollector;
import com.senmo.hitspeaker.logic.HitSpeakerEngine;
import java.nio.file.Path;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.network.chat.Component;

/** 客户端指令：/dadao（别名 /hitspeaker）。 */
public final class DadaoCommand {
	private DadaoCommand() {
	}

	public static void register(CommandDispatcher<FabricClientCommandSource> dispatcher) {
		dispatcher.register(buildRoot("dadao"));
		dispatcher.register(buildRoot("hitspeaker"));
	}

	private static com.mojang.brigadier.builder.LiteralArgumentBuilder<FabricClientCommandSource> buildRoot(String name) {
		return ClientCommandManager.literal(name)
				.executes(context -> status(context.getSource()))
				.then(ClientCommandManager.literal("on").executes(context -> {
					engine().setGlobalEnabled(true);
					String note = engine().policyNote();
					context.getSource().sendFeedback(Component.literal("【打到音响了】全局功能已开启。" + (note.isEmpty() ? "" : note)));
					return 1;
				}))
				.then(ClientCommandManager.literal("off").executes(context -> {
					engine().setGlobalEnabled(false);
					context.getSource().sendFeedback(Component.literal("【打到音响了】全局功能已关闭。"));
					return 1;
				}))
				.then(ClientCommandManager.literal("status").executes(context -> status(context.getSource())))
				.then(ClientCommandManager.literal("reload").executes(context -> {
					engine().reloadConfig();
					context.getSource().sendFeedback(Component.literal("【打到音响了】配置与曲目已重载。"));
					return 1;
				}))
				.then(ClientCommandManager.literal("dump").executes(context -> dump(context.getSource())))
				.then(ClientCommandManager.literal("debug")
						.executes(context -> debugStatus(context.getSource()))
						.then(ClientCommandManager.literal("on").executes(context -> setDebug(context.getSource(), true)))
						.then(ClientCommandManager.literal("off").executes(context -> setDebug(context.getSource(), false))));
	}

	private static HitSpeakerEngine engine() {
		return HitSpeakerClient.engine();
	}

	private static int status(FabricClientCommandSource source) {
		source.sendFeedback(Component.literal(engine().statusText()));
		return 1;
	}

	private static int dump(FabricClientCommandSource source) {
		DevDataCollector collector = HitSpeakerClient.collector();
		if (collector == null) {
			source.sendError(Component.literal("【打到音响了】发布版已禁用调试数据采集，无法导出快照。"));
			return 0;
		}
		Path file = collector.dumpNow();
		if (file == null) {
			source.sendError(Component.literal("【打到音响了】导出快照失败，详情见日志。"));
			return 0;
		}
		source.sendFeedback(Component.literal("【打到音响了】已导出快照：" + file));
		return 1;
	}

	private static int debugStatus(FabricClientCommandSource source) {
		DevDataCollector collector = HitSpeakerClient.collector();
		if (collector == null) {
			source.sendFeedback(Component.literal("【打到音响了】发布版已禁用调试数据采集。"));
			return 1;
		}
		boolean collecting = collector.isActive() && ConfigManager.get().devDataCollection && engine().policyEnabled();
		String status;
		if (!engine().policyEnabled()) {
			status = "已暂停（当前环境自动关闭）";
		} else if (!ConfigManager.get().devDataCollection) {
			status = "关闭（配置 devDataCollection=false）";
		} else {
			status = collecting ? "开启" : "关闭（本次会话手动关闭）";
		}
		source.sendFeedback(Component.literal("【打到音响了】开发调试采集：" + status
				+ "；配置项 devDataCollection=" + ConfigManager.get().devDataCollection
				+ "；当前会话日志：" + (DebugLogger.textLogPath() == null ? "未创建" : DebugLogger.textLogPath())));
		return 1;
	}

	private static int setDebug(FabricClientCommandSource source, boolean active) {
		DevDataCollector collector = HitSpeakerClient.collector();
		if (collector == null) {
			source.sendError(Component.literal("【打到音响了】发布版已禁用调试数据采集，不能开启。"));
			return 0;
		}
		collector.setActive(active);
		DebugLogger.event("debug_toggle", "调试采集已" + (active ? "开启" : "关闭"));
		String suffix = !ConfigManager.get().devDataCollection && active ? "（注意：配置文件中 devDataCollection=false，仍不会采集）" : "";
		if (!engine().policyEnabled() && active) {
			suffix += "（当前环境自动关闭，强制启用后才开始采集）";
		}
		source.sendFeedback(Component.literal("【打到音响了】开发调试采集已" + (active ? "开启" : "关闭") + suffix));
		return 1;
	}
}
