package com.senmo.hitspeaker.audio;

import net.minecraft.client.resources.sounds.AbstractSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;

/** 击杀后播放一次的全局音乐，音量随原版音符盒/唱片机滑条。 */
public final class KillSoundInstance extends AbstractSoundInstance {
	public KillSoundInstance(SoundEvent soundEvent) {
		super(soundEvent, SoundSource.RECORDS, SoundInstance.createUnseededRandom());
		this.looping = false;
		this.relative = true;
		this.attenuation = SoundInstance.Attenuation.NONE;
		this.volume = 1.0F;
		this.pitch = 1.0F;
	}
}
