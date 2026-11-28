package com.heenrick.stashmover.util;

import net.minecraft.core.BlockPos;

import java.util.List;

/**
 * One container the bot can open. A double chest is ONE container with two {@code parts}.
 *
 * @param pos     the position used as the container's id (for double chests: the "smaller" half)
 * @param parts   every block that belongs to this container
 * @param fed     a working hopper is pushing items INTO this container (it can refill after we empty it)
 * @param drained a working hopper under this container is pulling items OUT of it
 * @param hopper  this container is itself a hopper
 */
public record StashContainer(BlockPos pos, List<BlockPos> parts, boolean fed, boolean drained, boolean hopper) {
    public String key() {
        return SharedState.key(pos);
    }
}
