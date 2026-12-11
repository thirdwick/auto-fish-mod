package com.thirdwick.autofish.fishing;

import com.thirdwick.autofish.config.AutoFishConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.entity.EntityPlayerSP;
import net.minecraft.entity.projectile.EntityFishHook;
import net.minecraft.item.ItemFishingRod;
import net.minecraft.item.ItemStack;
import net.minecraft.network.play.client.C08PacketPlayerBlockPlacement;
import net.minecraft.world.World;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import net.minecraftforge.fml.common.gameevent.TickEvent;

import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;

public class AutoFishingController {
    private enum Action {
        NONE, REEL, CAST
    }

    private static final long RETRY_DELAY_MILLIS = 100L;
    private static final long BOBBER_TIMEOUT_SECONDS = 3L;
    private static final int MIN_BOBBER_AGE_TICKS = 10;
    private static final int MIN_SPLASH_BOBBER_AGE_TICKS = 20;
    private static final int REQUIRED_STABLE_TICKS = 5;
    private static final double STABLE_MOTION_LIMIT = 0.04D;
    private static final double BITE_MOTION_DELTA = 0.04D;
    private static final double BITE_VERTICAL_DROP = 0.08D;
    private static final double BOBBER_SOUND_RADIUS_SQUARED = 9.0D;

    private final Minecraft minecraft = Minecraft.getMinecraft();
    private Action action = Action.NONE;
    private EntityFishHook trackedBobber;
    private EntityFishHook targetHook;
    private double lastBobberY;
    private double lastBobberMotionY;
    private int bobberAgeTicks;
    private int stableBobberTicks;
    private boolean hasPreviousBobberState;
    private boolean biteTriggered;
    private boolean waitingForRetraction;
    private long actionAtNanos;
    private long awaitingBobberUntilNanos;

    @SubscribeEvent
    public void onPlaySound(PlaySoundEvent event) {
        EntityFishHook bobber = trackedBobber;
        if (!AutoFishConfig.autoFishEnabled || !"random.splash".equals(event.name) || bobber == null || bobber.isDead
                || action != Action.NONE || biteTriggered) {
            return;
        }

        double x = event.sound.getXPosF() - bobber.posX;
        double y = event.sound.getYPosF() - bobber.posY;
        double z = event.sound.getZPosF() - bobber.posZ;
        double distanceSquared = x * x + y * y + z * z;
        if (distanceSquared > BOBBER_SOUND_RADIUS_SQUARED) {
            return;
        }

        if (bobberAgeTicks < MIN_SPLASH_BOBBER_AGE_TICKS || stableBobberTicks < 3) {
            return;
        }

        triggerBite(bobber);
    }

    @SubscribeEvent
    public void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }

        EntityPlayerSP player = minecraft.thePlayer;
        World world = minecraft.theWorld;
        if (!AutoFishConfig.autoFishEnabled || player == null || world == null) {
            stop();
            return;
        }

        ItemStack heldItem = player.inventory.mainInventory[player.inventory.currentItem];
        if (heldItem == null || !(heldItem.getItem() instanceof ItemFishingRod)) {
            stop();
            return;
        }
        if (player.sendQueue == null) {
            return;
        }
        if (minecraft.currentScreen != null) {
            return;
        }

        EntityFishHook bobber = findOwnedBobber(player);
        updateBobberTracking(bobber);

        if (bobber != null) {
            awaitingBobberUntilNanos = 0L;
            if (action == Action.CAST && !waitingForRetraction) {
                clearPendingAction();
            }
            detectBite(bobber);
        } else if (action == Action.NONE) {
            long now = System.nanoTime();
            if (now < awaitingBobberUntilNanos) {
                return;
            }
            if (awaitingBobberUntilNanos != 0L) {
                awaitingBobberUntilNanos = 0L;
            }
            schedule(Action.CAST, randomDelay(AutoFishConfig.recastDelayMin, AutoFishConfig.recastDelayMax));
        }

        if (action == Action.NONE || System.nanoTime() < actionAtNanos) {
            return;
        }

        if (action == Action.REEL) {
            if (bobber == null || bobber != targetHook || bobber.isDead) {
                clearPendingAction();
                return;
            }

            if (sendRodUse(player)) {
                waitingForRetraction = true;
                schedule(Action.CAST, randomDelay(AutoFishConfig.recastDelayMin, AutoFishConfig.recastDelayMax));
            } else {
                clearPendingAction();
            }
        } else if (action == Action.CAST) {
            if (bobber != null && !bobber.isDead) {
                actionAtNanos = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(RETRY_DELAY_MILLIS);
                return;
            }

            if (sendRodUse(player)) {
                awaitingBobberUntilNanos = System.nanoTime() + TimeUnit.SECONDS.toNanos(BOBBER_TIMEOUT_SECONDS);
                clearPendingAction();
            } else {
                actionAtNanos = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(RETRY_DELAY_MILLIS);
            }
        }
    }

    private EntityFishHook findOwnedBobber(EntityPlayerSP player) {
        EntityFishHook playerBobber = player.fishEntity;
        if (playerBobber != null && !playerBobber.isDead && playerBobber.angler == player) {
            return playerBobber;
        }

        for (Object entity : minecraft.theWorld.loadedEntityList) {
            if (entity instanceof EntityFishHook) {
                EntityFishHook hook = (EntityFishHook) entity;
                if (!hook.isDead && hook.angler == player) {
                    return hook;
                }
            }
        }
        return null;
    }

    private void updateBobberTracking(EntityFishHook bobber) {
        if (bobber != trackedBobber) {
            trackedBobber = bobber;
            bobberAgeTicks = 0;
            stableBobberTicks = 0;
            hasPreviousBobberState = false;
            biteTriggered = false;
        }
    }

    private void detectBite(EntityFishHook bobber) {
        if (!hasPreviousBobberState) {
            rememberBobberState(bobber);
            return;
        }

        double motionDelta = Math.abs(bobber.motionY - lastBobberMotionY);
        double downwardMovement = lastBobberY - bobber.posY;
        boolean wasSettled = bobberAgeTicks >= MIN_BOBBER_AGE_TICKS && stableBobberTicks >= REQUIRED_STABLE_TICKS;
        boolean motionImpulse = motionDelta >= BITE_MOTION_DELTA && Math.abs(bobber.motionY) >= BITE_MOTION_DELTA;
        if (wasSettled && (motionImpulse || downwardMovement >= BITE_VERTICAL_DROP)) {
            triggerBite(bobber);
        }

        double verticalChange = Math.abs(lastBobberY - bobber.posY);
        if (Math.abs(bobber.motionY) <= STABLE_MOTION_LIMIT && verticalChange <= STABLE_MOTION_LIMIT) {
            stableBobberTicks++;
        } else {
            stableBobberTicks = 0;
        }
        bobberAgeTicks++;
        rememberBobberState(bobber);
    }

    private void triggerBite(EntityFishHook bobber) {
        if (action != Action.NONE || biteTriggered) {
            return;
        }

        biteTriggered = true;
        targetHook = bobber;
        schedule(Action.REEL, randomDelay(AutoFishConfig.reactionDelayMin, AutoFishConfig.reactionDelayMax));
    }

    private void rememberBobberState(EntityFishHook bobber) {
        lastBobberY = bobber.posY;
        lastBobberMotionY = bobber.motionY;
        hasPreviousBobberState = true;
    }

    private boolean sendRodUse(EntityPlayerSP player) {
        ItemStack heldItem = player.inventory.mainInventory[player.inventory.currentItem];
        if (heldItem == null || !(heldItem.getItem() instanceof ItemFishingRod)) {
            return false;
        }

        player.sendQueue.addToSendQueue(new C08PacketPlayerBlockPlacement(heldItem));
        return true;
    }

    private long randomDelay(float minimum, float maximum) {
        long min = Math.max(0L, Math.round(minimum));
        long max = Math.max(min, Math.round(maximum));
        if (!AutoFishConfig.randomizeDelays || min == max) {
            return min;
        }
        return ThreadLocalRandom.current().nextLong(min, max + 1L);
    }

    private void schedule(Action nextAction, long delayMillis) {
        action = nextAction;
        actionAtNanos = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(delayMillis);
    }

    private void stop() {
        clearPendingAction();
        clearTrackedBobber();
        awaitingBobberUntilNanos = 0L;
    }

    private void clearPendingAction() {
        action = Action.NONE;
        targetHook = null;
        waitingForRetraction = false;
        actionAtNanos = 0L;
    }

    private void clearTrackedBobber() {
        trackedBobber = null;
        bobberAgeTicks = 0;
        stableBobberTicks = 0;
        hasPreviousBobberState = false;
        biteTriggered = false;
    }
}
