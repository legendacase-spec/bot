package com.sortbot.mixin;

import com.sortbot.command.SortBotCommandHandler;
import net.minecraft.network.packet.c2s.play.ChatMessageC2SPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ServerPlayNetworkHandler.class)
public abstract class ServerPlayNetworkHandlerMixin {
    @Shadow
    public ServerPlayerEntity player;

    /**
     * Note: Fabric API 0.42.0+1.16 has no ServerMessageEvents.
     * Inject at HEAD of onGameMessage, cancel broadcast, and dispatch onto the server thread.
     */
    @Inject(method = "onGameMessage", at = @At("HEAD"), cancellable = true)
    private void sortbot$onGameMessage(ChatMessageC2SPacket packet, CallbackInfo ci) {
        String message = packet.getChatMessage();
        if (!SortBotCommandHandler.isBotCommand(message)) {
            return;
        }
        ci.cancel();
        MinecraftServer server = player.getServer();
        if (server != null) {
            server.execute(() -> SortBotCommandHandler.handle(player, message));
        }
    }
}
