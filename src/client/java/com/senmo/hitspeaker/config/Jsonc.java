package com.senmo.hitspeaker.config;

/** 去掉 JSONC 风格的 // 与块注释，字符串内部内容保持原样。 */
final class Jsonc {
	private Jsonc() {
	}

	static String stripComments(String input) {
		StringBuilder out = new StringBuilder(input.length());
		boolean inString = false;
		boolean escaped = false;
		int i = 0;
		while (i < input.length()) {
			char c = input.charAt(i);
			if (inString) {
				out.append(c);
				if (escaped) {
					escaped = false;
				} else if (c == '\\') {
					escaped = true;
				} else if (c == '"') {
					inString = false;
				}
				i++;
				continue;
			}
			if (c == '"') {
				inString = true;
				out.append(c);
				i++;
				continue;
			}
			if (c == '/' && i + 1 < input.length()) {
				char next = input.charAt(i + 1);
				if (next == '/') {
					i += 2;
					while (i < input.length() && input.charAt(i) != '\n' && input.charAt(i) != '\r') {
						i++;
					}
					continue;
				}
				if (next == '*') {
					i += 2;
					while (i + 1 < input.length() && !(input.charAt(i) == '*' && input.charAt(i + 1) == '/')) {
						if (input.charAt(i) == '\n') {
							out.append('\n');
						}
						i++;
					}
					i += 2;
					continue;
				}
			}
			out.append(c);
			i++;
		}
		return out.toString();
	}
}
