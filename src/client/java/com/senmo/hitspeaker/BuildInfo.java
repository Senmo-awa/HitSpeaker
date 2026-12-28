package com.senmo.hitspeaker;

import java.io.InputStream;
import java.util.Properties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** 构建信息。是否启用开发版采集只由构建时写入的资源决定，发布版恒为关闭。 */
public final class BuildInfo {
	private static final Logger LOGGER = LoggerFactory.getLogger(HitSpeakerClient.MOD_ID);
	private static final boolean DEV;
	private static final String VERSION;

	static {
		boolean dev = false;
		String version = "unknown";
		try (InputStream in = BuildInfo.class.getResourceAsStream("/hitspeaker-build.properties")) {
			if (in != null) {
				Properties properties = new Properties();
				properties.load(in);
				version = properties.getProperty("version", "unknown");
				dev = Boolean.parseBoolean(properties.getProperty("devBuild", "false"));
			}
		} catch (Exception e) {
			LOGGER.warn("读取构建信息失败，按发布版处理", e);
		}
		DEV = dev && version.contains("dev");
		VERSION = version;
	}

	private BuildInfo() {
	}

	public static boolean isDev() {
		return DEV;
	}

	public static String version() {
		return VERSION;
	}
}
