package com.senmo.hitspeaker.debug;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.senmo.hitspeaker.BuildInfo;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 调试日志：开发版写文本与 JSONL；发布版不创建文件。 */
public final class DebugLogger {
	private static final Logger LOGGER = LoggerFactory.getLogger("hitspeaker");
	private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();
	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS");
	private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

	private static BufferedWriter jsonWriter;
	private static BufferedWriter textWriter;
	private static Path jsonPath;
	private static Path textPath;

	private DebugLogger() {
	}

	public static synchronized void init(Path gameDir) {
		if (!BuildInfo.isDev()) {
			LOGGER.info("[打到音响了] 发布版：已禁用开发调试采集");
			return;
		}
		try {
			Path dir = gameDir.resolve("logs").resolve("hitspeaker");
			Files.createDirectories(dir);
			String stamp = LocalDateTime.now().format(FILE_TIME);
			jsonPath = dir.resolve("session-" + stamp + ".jsonl");
			textPath = dir.resolve("session-" + stamp + ".log");
			jsonWriter = Files.newBufferedWriter(jsonPath, StandardCharsets.UTF_8);
			textWriter = Files.newBufferedWriter(textPath, StandardCharsets.UTF_8);
			writeText("信息", "调试日志已启动，版本 " + BuildInfo.version());
			event("session_start", "游戏启动", null);
		} catch (IOException e) {
			LOGGER.warn("[打到音响了] 创建调试日志失败，本次不写文件", e);
			closeQuietly();
		}
	}

	public static boolean isDev() {
		return BuildInfo.isDev();
	}

	public static boolean hasFile() {
		return textWriter != null;
	}

	public static Path textLogPath() {
		return textPath;
	}

	public static Path jsonLogPath() {
		return jsonPath;
	}

	public static synchronized void info(String message) {
		LOGGER.info("[打到音响了] {}", message);
		writeText("信息", message);
	}

	public static synchronized void warn(String message) {
		LOGGER.warn("[打到音响了] {}", message);
		writeText("警告", message);
	}

	public static synchronized void warn(String message, Throwable throwable) {
		LOGGER.warn("[打到音响了] {}", message, throwable);
		writeText("警告", message + " | " + throwable);
	}

	public static synchronized void error(String message, Throwable throwable) {
		LOGGER.error("[打到音响了] {}", message, throwable);
		writeText("错误", message + " | " + throwable);
	}

	public static synchronized void event(String type, String message, JsonObject data) {
		if (!BuildInfo.isDev() || jsonWriter == null) {
			return;
		}
		String now = LocalDateTime.now().format(TIME);
		JsonObject root = new JsonObject();
		root.addProperty("time", now);
		root.addProperty("type", type);
		root.addProperty("message", message == null ? "" : message);
		if (data != null) {
			root.add("data", data);
		}
		try {
			jsonWriter.write(GSON.toJson(root));
			jsonWriter.newLine();
			jsonWriter.flush();
			writeText(type, message);
		} catch (IOException e) {
			LOGGER.warn("[打到音响了] 写调试日志失败", e);
		}
	}

	public static void event(String type, String message) {
		event(type, message, null);
	}

	private static void writeText(String type, String message) {
		if (textWriter == null) {
			return;
		}
		try {
			textWriter.write("[" + LocalDateTime.now().format(TIME) + "] [" + type + "] " + message);
			textWriter.newLine();
			textWriter.flush();
		} catch (IOException e) {
			LOGGER.warn("[打到音响了] 写文本日志失败", e);
		}
	}

	public static synchronized void close() {
		if (jsonWriter != null) {
			event("session_end", "游戏退出", null);
		}
		closeQuietly();
	}

	private static void closeQuietly() {
		try {
			if (jsonWriter != null) {
				jsonWriter.close();
			}
		} catch (IOException ignored) {
		}
		try {
			if (textWriter != null) {
				textWriter.close();
			}
		} catch (IOException ignored) {
		}
		jsonWriter = null;
		textWriter = null;
	}
}
