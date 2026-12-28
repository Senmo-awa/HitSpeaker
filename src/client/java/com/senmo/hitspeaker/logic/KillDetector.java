package com.senmo.hitspeaker.logic;

import com.senmo.hitspeaker.config.HitSpeakerConfig;
import com.senmo.hitspeaker.debug.DebugLogger;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;
import net.minecraft.client.Minecraft;
import net.minecraft.world.scores.PlayerTeam;

/** 从服务器系统消息中识别“自己击杀玩家”的消息格式。 */
public final class KillDetector {
	private static final String DAMAGE_VERBS = "(?:击杀|杀死|击败|干掉|淘汰|丢进了虚空|丢进虚空|推下了悬崖|推下悬崖|射杀|刺穿|粉碎|炸死|烧死|打死了)";
	private static final String[] WEAPON_WORDS = {"下界合金剑", "钻石剑", "铁剑", "石剑", "金剑", "木剑", "重锤", "长矛", "三叉戟", "锤", "矛", "弓", "弩", "剑", "斧"};

	private List<Pattern> ignoredPrefixPatterns = List.of();

	public void reload(HitSpeakerConfig cfg) {
		List<Pattern> compiled = new ArrayList<>();
		for (String raw : cfg.ignoredPrefixPatterns) {
			try {
				compiled.add(Pattern.compile(raw));
			} catch (PatternSyntaxException e) {
				DebugLogger.warn("ignoredPrefixPatterns 中存在无效正则：" + raw);
			}
		}
		ignoredPrefixPatterns = compiled;
	}

	public KillInfo detect(Minecraft mc, String rawText) {
		if (mc.player == null || rawText == null || rawText.isEmpty()) {
			return null;
		}
		String text = stripFormatting(rawText);
		String self = mc.player.getScoreboardName();

		// 1) 直接以自己名字记功的击杀：xxx被Senmo_awa击杀 / 丢进了虚空 / 推下了悬崖 / 与自己战斗时断开连接
		boolean selfCredited = false;
		boolean disconnect = text.contains("在与" + self + "战斗时断开连接");
		if (disconnect) {
			selfCredited = true;
		} else {
			Pattern direct = Pattern.compile("被" + Pattern.quote(self) + "(?![A-Za-z0-9_])(?:的)?[^。！!]{0,24}?" + DAMAGE_VERBS);
			selfCredited = direct.matcher(text).find();
		}
		if (selfCredited) {
			String damageType = classifyDamage(text);
			String victim = victimBeforeFirstBei(text);
			return new KillInfo(true, false, victim, damageType, damageType, text);
		}

		// 2) 团队记功：xxx被红队的重锤粉碎了！——无法直接看出是谁，交给上层结合阵营/手持物品判断
		String teamLabel = currentTeamLabel(mc);
		if (teamLabel != null && !teamLabel.isEmpty()) {
			Pattern teamKill = Pattern.compile("被" + Pattern.quote(teamLabel) + "的([^。！!，,]{1,16}?)" + DAMAGE_VERBS);
			Matcher matcher = teamKill.matcher(text);
			if (matcher.find()) {
				String victim = victimBeforeFirstBei(text);
				if (victim != null && victim.equalsIgnoreCase(self)) {
					return null;
				}
				String weapon = matcher.group(1).trim();
				return new KillInfo(false, true, victim, weapon, weapon, text);
			}
		}
		return null;
	}

	private static String classifyDamage(String text) {
		if (text.contains("丢进了虚空") || text.contains("丢进虚空")) {
			return "虚空";
		}
		if (text.contains("推下了悬崖") || text.contains("推下悬崖")) {
			return "悬崖";
		}
		if (text.contains("断开连接")) {
			return "断线";
		}
		for (String weapon : WEAPON_WORDS) {
			if (text.contains(weapon)) {
				return weapon;
			}
		}
		return "";
	}

	private static String victimBeforeFirstBei(String text) {
		int index = text.indexOf("被");
		if (index > 0) {
			return text.substring(0, index).trim();
		}
		int disconnectIndex = text.indexOf("在与");
		if (disconnectIndex > 0) {
			return text.substring(0, disconnectIndex).trim();
		}
		return "";
	}

	/** 当前计分板队伍前缀的简单标签，例如 [红队] -> 红队；没有队伍前缀时返回 null。 */
	public String currentTeamLabel(Minecraft mc) {
		if (mc.level == null || mc.player == null) {
			return null;
		}
		PlayerTeam team = mc.level.getScoreboard().getPlayersTeam(mc.player.getScoreboardName());
		if (team == null) {
			return null;
		}
		String clean = stripFormatting(team.getPlayerPrefix().getString()).trim();
		if (clean.isEmpty()) {
			return null;
		}
		List<String> tags = new ArrayList<>();
		int i = 0;
		while (i < clean.length()) {
			while (i < clean.length() && Character.isWhitespace(clean.charAt(i))) {
				i++;
			}
			if (i >= clean.length()) {
				break;
			}
			char open = clean.charAt(i);
			char close = switch (open) {
				case '[' -> ']';
				case '【' -> '】';
				case '<' -> '>';
				case '「' -> '」';
				default -> 0;
			};
			if (close == 0) {
				break;
			}
			int end = clean.indexOf(close, i + 1);
			if (end < 0) {
				break;
			}
			tags.add(clean.substring(i, end + 1));
			i = end + 1;
		}
		String label = null;
		for (String tag : tags) {
			if (!isIgnored(tag)) {
				label = tag;
			}
		}
		if (label == null) {
			for (String tag : tags) {
				return null;
			}
			label = clean;
			if (isIgnored(label)) {
				return null;
			}
		}
		return stripOuterBrackets(label).trim();
	}

	private boolean isIgnored(String tag) {
		for (Pattern pattern : ignoredPrefixPatterns) {
			if (pattern.matcher(tag).matches()) {
				return true;
			}
		}
		return false;
	}

	private static String stripOuterBrackets(String label) {
		if (label.startsWith("[") && label.endsWith("]") && label.length() > 2) {
			return label.substring(1, label.length() - 1);
		}
		if (label.startsWith("【") && label.endsWith("】") && label.length() > 2) {
			return label.substring(1, label.length() - 1);
		}
		if (label.startsWith("<") && label.endsWith(">") && label.length() > 2) {
			return label.substring(1, label.length() - 1);
		}
		return label;
	}

	private static String stripFormatting(String text) {
		return text.replaceAll("(?i)§[0-9a-fk-or]", "");
	}

	public record KillInfo(boolean selfCredited, boolean teamCredited, String victim, String damageType,
			String weaponText, String text) {
	}
}
