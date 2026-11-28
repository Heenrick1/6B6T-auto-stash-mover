package com.heenrick.stashmover.util;

import meteordevelopment.meteorclient.utils.Utils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

import static meteordevelopment.meteorclient.MeteorClient.mc;

/**
 * Finds containers inside an area (only in chunks your client has loaded) and works out how
 * hoppers are connected to them.
 */
public final class ContainerScanner {
    private ContainerScanner() {}

    public static List<StashContainer> scan(Area area, Predicate<BlockEntity> include) {
        List<BlockPos> hoppers = new ArrayList<>();
        List<BlockEntity> matches = new ArrayList<>();

        for (BlockEntity be : Utils.blockEntities()) {
            BlockPos p = be.getBlockPos();
            // Hoppers just outside the area still matter (e.g. one under a chest on the edge).
            if (be instanceof HopperBlockEntity && area.contains(Vec3.atCenterOf(p), 2)) hoppers.add(p.immutable());
            if (area.contains(p) && include.test(be)) matches.add(be);
        }

        Set<BlockPos> seen = new HashSet<>();
        List<List<BlockPos>> groups = new ArrayList<>();
        List<Boolean> isHopper = new ArrayList<>();

        for (BlockEntity be : matches) {
            BlockPos p = be.getBlockPos().immutable();
            if (seen.contains(p)) continue;

            List<BlockPos> parts = new ArrayList<>();
            parts.add(p);

            if (be instanceof ChestBlockEntity) {
                BlockState state = be.getBlockState();
                if (state.hasProperty(ChestBlock.TYPE) && state.hasProperty(ChestBlock.FACING)) {
                    ChestType type = state.getValue(ChestBlock.TYPE);
                    if (type == ChestType.LEFT || type == ChestType.RIGHT) {
                        Direction facing = state.getValue(ChestBlock.FACING);
                        BlockPos other = p.relative(type == ChestType.LEFT ? facing.getClockWise() : facing.getCounterClockWise());
                        parts.add(other.immutable());
                    }
                }
            }

            parts.sort(ContainerScanner::compare);
            seen.addAll(parts);
            groups.add(parts);
            isHopper.add(be instanceof HopperBlockEntity);
        }

        List<StashContainer> result = new ArrayList<>();
        for (int i = 0; i < groups.size(); i++) {
            List<BlockPos> parts = groups.get(i);
            boolean fed = false;
            boolean drained = false;

            for (BlockPos h : hoppers) {
                BlockState hs = mc.level.getBlockState(h);
                if (!(hs.getBlock() instanceof HopperBlock)) continue;
                // A hopper powered by redstone is locked and moves nothing.
                if (hs.hasProperty(HopperBlock.ENABLED) && !hs.getValue(HopperBlock.ENABLED)) continue;

                Direction facing = hs.getValue(HopperBlock.FACING);
                if (!parts.contains(h) && parts.contains(h.relative(facing))) fed = true;   // pushes into us
                if (parts.contains(h.above())) drained = true;                             // pulls out of us
            }

            // A hopper container is also "fed" when there is a container above it for it to pull from.
            if (isHopper.get(i)) {
                BlockEntity above = mc.level.getBlockEntity(parts.getFirst().above());
                if (above instanceof Container && !(above instanceof EnderChestBlockEntity)) fed = true;
            }

            result.add(new StashContainer(parts.getFirst(), List.copyOf(parts), fed, drained, isHopper.get(i)));
        }

        // Sorted bottom-to-top, then by x, then z: this is the order the dropoff gets filled in.
        result.sort(Comparator.comparing(StashContainer::pos, ContainerScanner::compare));
        return result;
    }

    /** Finds the ender chest closest to the area's centre, within {@code range} blocks of the area. */
    public static BlockPos findEnderChest(Area area, double range) {
        BlockPos best = null;
        double bestDist = Double.MAX_VALUE;
        Vec3 c = area.center();
        for (BlockEntity be : Utils.blockEntities()) {
            if (!(be instanceof EnderChestBlockEntity)) continue;
            BlockPos p = be.getBlockPos();
            if (!area.contains(Vec3.atCenterOf(p), range)) continue;
            double d = Vec3.atCenterOf(p).distanceToSqr(c);
            if (d < bestDist) {
                bestDist = d;
                best = p.immutable();
            }
        }
        return best;
    }

    public static int compare(BlockPos a, BlockPos b) {
        if (a.getY() != b.getY()) return Integer.compare(a.getY(), b.getY());
        if (a.getX() != b.getX()) return Integer.compare(a.getX(), b.getX());
        return Integer.compare(a.getZ(), b.getZ());
    }
}
