package com.heenrick.stashmover.util;

import meteordevelopment.meteorclient.pathing.NopPathManager;
import meteordevelopment.meteorclient.pathing.PathManagers;
import meteordevelopment.meteorclient.utils.player.Rotations;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.List;

import static meteordevelopment.meteorclient.MeteorClient.mc;

/**
 * Gets the player within reach of a block.
 * <p>
 * Uses Baritone when it is installed (best for messy stashes). Without Baritone it simply
 * looks at the target and walks forward, jumping when it bumps into something. That is enough
 * for a flat, open stash room.
 */
public class Walker {
    public enum Result { WALKING, ARRIVED, FAILED }

    private List<BlockPos> parts = List.of();
    private BlockPos stand;
    private double reach;
    private boolean baritone;
    private boolean active;
    private int ticks;
    private int lastProgressTick;
    private double bestDist;

    public static boolean baritoneInstalled() {
        return !(PathManagers.get() instanceof NopPathManager);
    }

    public void start(List<BlockPos> targetParts, double reach, boolean useBaritone) {
        stop();
        this.parts = targetParts;
        this.reach = reach;
        this.ticks = 0;
        this.lastProgressTick = 0;
        this.bestDist = Double.MAX_VALUE;
        this.stand = findStandPos();
        this.active = true;
        this.baritone = useBaritone && baritoneInstalled();

        if (inReach()) return;
        if (baritone) PathManagers.get().moveTo(stand != null ? stand : parts.getFirst());
    }

    public Result tick() {
        if (!active) return Result.FAILED;
        ticks++;

        if (inReach()) {
            stop();
            return Result.ARRIVED;
        }

        double d = distance();
        if (d < bestDist - 0.25) {
            bestDist = d;
            lastProgressTick = ticks;
        }

        // No progress for 10 seconds: give up on this target.
        if (ticks - lastProgressTick > 200) {
            stop();
            return Result.FAILED;
        }

        if (baritone) {
            // If Baritone could not find a path, fall back to simple walking.
            if (!PathManagers.get().isPathing() && ticks > 40) {
                baritone = false;
            }
        }

        if (!baritone) simpleWalk();
        return Result.WALKING;
    }

    public void stop() {
        if (active && baritone && baritoneInstalled()) PathManagers.get().stop();
        active = false;
        releaseKeys();
    }

    public boolean inReach() {
        return distance() <= reach;
    }

    /** Distance from the player's eyes to the closest part of the target. */
    public double distance() {
        if (mc.player == null || parts.isEmpty()) return Double.MAX_VALUE;
        Vec3 eyes = mc.player.getEyePosition();
        double best = Double.MAX_VALUE;
        for (BlockPos p : parts) best = Math.min(best, eyes.distanceTo(Vec3.atCenterOf(p)));
        return best;
    }

    /** The part of the target that is closest to the player (the one we click on). */
    public BlockPos closestPart() {
        Vec3 eyes = mc.player.getEyePosition();
        BlockPos best = parts.getFirst();
        double bestD = Double.MAX_VALUE;
        for (BlockPos p : parts) {
            double d = eyes.distanceToSqr(Vec3.atCenterOf(p));
            if (d < bestD) {
                bestD = d;
                best = p;
            }
        }
        return best;
    }

    private void simpleWalk() {
        Vec3 goal = stand != null ? Vec3.atBottomCenterOf(stand) : Vec3.atCenterOf(parts.getFirst());
        Vec3 pos = mc.player.position();
        double horizontal = Math.hypot(goal.x - pos.x, goal.z - pos.z);

        if (horizontal < 0.35) {
            releaseKeys();
            return;
        }

        mc.player.setYRot((float) Rotations.getYaw(goal));
        mc.options.keyUp.setDown(true);
        mc.options.keyJump.setDown(mc.player.horizontalCollision && mc.player.onGround());
    }

    private void releaseKeys() {
        if (mc.options == null) return;
        mc.options.keyUp.setDown(false);
        mc.options.keyJump.setDown(false);
    }

    /** Looks for a free block next to the target where the player can stand and reach it. */
    private BlockPos findStandPos() {
        if (mc.player == null || mc.level == null) return null;
        BlockPos best = null;
        double bestD = Double.MAX_VALUE;
        Vec3 player = mc.player.position();

        for (BlockPos part : parts) {
            for (int dx = -3; dx <= 3; dx++) {
                for (int dy = -2; dy <= 1; dy++) {
                    for (int dz = -3; dz <= 3; dz++) {
                        BlockPos feet = part.offset(dx, dy, dz);
                        if (!passable(feet) || !passable(feet.above()) || passable(feet.below())) continue;

                        Vec3 eyes = Vec3.atBottomCenterOf(feet).add(0, 1.62, 0);
                        if (eyes.distanceTo(Vec3.atCenterOf(part)) > reach - 0.4) continue;

                        double d = Vec3.atBottomCenterOf(feet).distanceToSqr(player);
                        if (d < bestD) {
                            bestD = d;
                            best = feet.immutable();
                        }
                    }
                }
            }
        }
        return best;
    }

    private static boolean passable(BlockPos p) {
        BlockState s = mc.level.getBlockState(p);
        return s.getCollisionShape(mc.level, p).isEmpty() && s.getFluidState().isEmpty();
    }
}
