package com.senmo.hitspeaker.audio;

import net.minecraft.resources.Identifier;

/** 一首可播放的曲目。 */
public record TrackOption(Identifier eventId, String label, boolean builtin, String source) {
}
