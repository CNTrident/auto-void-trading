package com.cntrident.autovoidtrading.mixin;

import com.cntrident.autovoidtrading.network.NetworkTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundContainerSetContentPacket;
import net.minecraft.network.protocol.game.ClientboundContainerSetSlotPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundOpenScreenPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ClientPacketListener.class)
public abstract class ClientPacketListenerMixin {
    @Unique private Vec3 autoVoidTrading$beforeMove;
    @Unique private boolean autoVoidTrading$beforeMoveInsideEndGateway;

    @Inject(method = "handleContainerContent", at = @At("TAIL"))
    private void autoVoidTrading$content(ClientboundContainerSetContentPacket packet, CallbackInfo ci) {
        NetworkTracker.recordContent(packet.containerId(), packet.stateId());
    }

    @Inject(method = "handleContainerSetSlot", at = @At("TAIL"))
    private void autoVoidTrading$slot(ClientboundContainerSetSlotPacket packet, CallbackInfo ci) {
        NetworkTracker.recordSlot(packet.getContainerId(), packet.getStateId());
    }

    @Inject(method = "handleOpenScreen", at = @At("TAIL"))
    private void autoVoidTrading$openScreen(ClientboundOpenScreenPacket packet, CallbackInfo ci) {
        NetworkTracker.recordOpenScreen(packet.getContainerId());
    }

    @Inject(method = "handleMovePlayer", at = @At("HEAD"))
    private void autoVoidTrading$beforePosition(ClientboundPlayerPositionPacket packet, CallbackInfo ci) {
        var player = Minecraft.getInstance().player;
        autoVoidTrading$beforeMove = player == null ? null : player.position();
        autoVoidTrading$beforeMoveInsideEndGateway = false;
        var level = Minecraft.getInstance().level;
        if (player != null && level != null) {
            BlockPos feet = player.blockPosition();
            autoVoidTrading$beforeMoveInsideEndGateway = level.getBlockState(feet).is(Blocks.END_GATEWAY)
                    || level.getBlockState(feet.above()).is(Blocks.END_GATEWAY);
        }
    }

    @Inject(method = "handleMovePlayer", at = @At("TAIL"))
    private void autoVoidTrading$afterPosition(ClientboundPlayerPositionPacket packet, CallbackInfo ci) {
        var player = Minecraft.getInstance().player;
        if (player != null && autoVoidTrading$beforeMove != null) {
            NetworkTracker.recordPositionJump(autoVoidTrading$beforeMove.distanceToSqr(player.position()),
                    autoVoidTrading$beforeMoveInsideEndGateway);
        }
    }
}
