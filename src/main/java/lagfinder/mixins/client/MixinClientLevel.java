package lagfinder.mixins.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.entity.Entity;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import lagfinder.core.Category;
import lagfinder.core.ProfileSession;

@Mixin(ClientLevel.class)
public abstract class MixinClientLevel {

    @WrapOperation(
        method = { "tickNonPassenger", "tickPassenger" },
        at = {
            @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;tick()V"),
            @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;rideTick()V")
        })
    private void lagfinder$tick(Entity entity, Operation<Void> original) {
        ProfileSession session = ProfileSession.current();
        if (session == null) {
            original.call(entity);
            return;
        }
        long outer = session.enter();
        long start = System.nanoTime();
        try {
            original.call(entity);
        } finally {
            session.record(Category.ENTITIES, entity, start, outer);
        }
    }
}
