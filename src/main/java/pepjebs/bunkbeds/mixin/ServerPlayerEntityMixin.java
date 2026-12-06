package pepjebs.bunkbeds.mixin;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.portal.TeleportTransition;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import pepjebs.bunkbeds.SpawnStackingComponent;

import java.util.Optional;

@Mixin(ServerPlayer.class)
public abstract class ServerPlayerEntityMixin extends Entity {

    // findRespawnAndUseSpawnBlock is static and isn't given the player, so remember who is respawning
    @Unique
    private static ServerPlayer bunkbeds$respawningPlayer;

    public ServerPlayerEntityMixin(EntityType<?> type, Level level) {
        super(type, level);
    }

    @Inject(method = "setRespawnPosition", at = @At("RETURN"))
    private void pushBedSpawn(ServerPlayer.RespawnConfig respawn, boolean sendMessage, CallbackInfo ci) {
        if (respawn == null || respawn.forced() || !(this.level() instanceof ServerLevel serverLevel)) {
            return;
        }
        var respawnData = respawn.respawnData();
        if (respawnData.dimension() == Level.OVERWORLD) {
            SpawnStackingComponent.get(serverLevel).pushPlayerSpawnPos(
                    serverLevel.getServer().overworld(),
                    this.getName().getString(),
                    respawnData.pos()
            );
        }
    }

    @Inject(method = "findRespawnPositionAndUseSpawnBlock", at = @At("HEAD"))
    private void rememberRespawningPlayer(
            boolean alive,
            TeleportTransition.PostTeleportTransition postTeleportTransition,
            CallbackInfoReturnable<TeleportTransition> cir
    ) {
        bunkbeds$respawningPlayer = (ServerPlayer) (Object) this;
    }

    @Inject(
            method = "findRespawnAndUseSpawnBlock",
            at = @At(value = "INVOKE", target = "Ljava/util/Optional;empty()Ljava/util/Optional;"),
            cancellable = true
    )
    private static void injectSpawnFromBedStack(
            ServerLevel level, ServerPlayer.RespawnConfig respawn, boolean consumeSpawnBlock,
            CallbackInfoReturnable<Optional<ServerPlayer.RespawnPosAngle>> cir
    ) {
        var player = bunkbeds$respawningPlayer;
        if (player == null) {
            return;
        }
        var overworld = level.getServer().overworld();
        var playerName = player.getName().getString();
        var component = SpawnStackingComponent.get(level);
        component.popPlayerSpawnPos(overworld, playerName);
        var spawns = component.playerSpawns(playerName);
        if (spawns == null || spawns.isEmpty()) {
            return;
        }
        var bedPos = spawns.get(0);
        var blockState = overworld.getBlockState(bedPos);
        var standUp = BedBlock.findStandUpPosition(
                EntityTypes.PLAYER, overworld, bedPos, blockState.getValue(BedBlock.FACING), respawn.respawnData().pitch());
        if (standUp.isEmpty()) {
            return;
        }
        cir.setReturnValue(Optional.of(ServerPlayer.RespawnPosAngle.of(
                standUp.get(), bedPos, respawn.respawnData().pitch())));
    }
}
