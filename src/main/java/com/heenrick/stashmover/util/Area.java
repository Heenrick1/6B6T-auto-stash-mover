package com.heenrick.stashmover.util;

import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * A box between two corners. {@code extraHeight} grows the box up and down so you can
 * stand on the floor when you set the corners and still include tall stacks of chests.
 */
public record Area(BlockPos a, BlockPos b, int extraHeight) {
    public int minX() { return Math.min(a.getX(), b.getX()); }
    public int minY() { return Math.min(a.getY(), b.getY()) - extraHeight; }
    public int minZ() { return Math.min(a.getZ(), b.getZ()); }
    public int maxX() { return Math.max(a.getX(), b.getX()); }
    public int maxY() { return Math.max(a.getY(), b.getY()) + extraHeight; }
    public int maxZ() { return Math.max(a.getZ(), b.getZ()); }

    /** Both corners left at 0,0,0 means "not set yet". */
    public boolean isSet() {
        return !(a.equals(BlockPos.ZERO) && b.equals(BlockPos.ZERO));
    }

    public boolean contains(BlockPos p) {
        return p.getX() >= minX() && p.getX() <= maxX()
            && p.getY() >= minY() && p.getY() <= maxY()
            && p.getZ() >= minZ() && p.getZ() <= maxZ();
    }

    /** True if the point is inside the box grown by {@code margin} blocks on every side. */
    public boolean contains(Vec3 v, double margin) {
        return v.x >= minX() - margin && v.x <= maxX() + 1 + margin
            && v.y >= minY() - margin && v.y <= maxY() + 1 + margin
            && v.z >= minZ() - margin && v.z <= maxZ() + 1 + margin;
    }

    public Vec3 center() {
        return new Vec3((minX() + maxX() + 1) / 2.0, (minY() + maxY() + 1) / 2.0, (minZ() + maxZ() + 1) / 2.0);
    }

    public AABB box() {
        return new AABB(minX(), minY(), minZ(), maxX() + 1, maxY() + 1, maxZ() + 1);
    }

    public int volume() {
        return (maxX() - minX() + 1) * (maxY() - minY() + 1) * (maxZ() - minZ() + 1);
    }

    @Override
    public String toString() {
        return "(" + minX() + ", " + minY() + ", " + minZ() + ") -> (" + maxX() + ", " + maxY() + ", " + maxZ() + ")";
    }
}
