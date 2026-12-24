package com.jesz.createdieselgenerators.client.sound;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

@Environment(EnvType.CLIENT)
public abstract class MachineSoundInstance extends AbstractTickableSoundInstance {
    private static final int RETRY_TICKS = 20;

    private int silentTicks;

    protected MachineSoundInstance(SoundEvent event, SoundSource source, RandomSource random) {
        super(event, source, random);
    }

    public boolean isLost() {
        if (isStopped())
            return true;
        if (Minecraft.getInstance().getSoundManager().isActive(this)) {
            silentTicks = 0;
            return false;
        }
        return ++silentTicks >= RETRY_TICKS;
    }
}
