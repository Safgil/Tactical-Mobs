package dev.tacticalmobs.mixin;

import dev.tacticalmobs.client.TacticalMobsClient;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SkyRenderer;
import net.minecraft.client.renderer.state.level.SkyRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Зелёное небо в кошмарную луну. Только клиент. */
@Mixin(SkyRenderer.class)
public abstract class SkyColorMixin {
    @Inject(method = "extractRenderState", at = @At("RETURN"), require = 0)
    private void tacticalmobs$greenSky(ClientLevel level, float partialTick, Camera camera,
                                       SkyRenderState state, CallbackInfo ci) {
        if (TacticalMobsClient.nightmare) state.skyColor = 0xFF1E8C32; // ARGB
    }
}
