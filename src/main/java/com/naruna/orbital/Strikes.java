package com.naruna.orbital;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

final class Strikes {
    private static final int FUSE = 80;

    static void nuke(ServerLevel level, BlockPos pos, int rings) {
        double x = pos.getX() + 0.5, y = pos.getY() + 72, z = pos.getZ() + 0.5;
        spawn(level, x, y, z, FUSE, 0.0, 0.0);
        for (int ring = 0; ring < rings; ring++) {
            int radius = ring < 10 ? (ring == 0 ? 12 : 12 + ring * 10) : 98 + (ring - 9) * 10;
            int count;
            if (ring == 0) count = 84;
            else if (ring == 1) count = 50;
            else if (ring <= 5) count = 70;
            else if (ring == 6) count = 90;
            else count = Math.min(100, Math.round(radius * 2 - ring * 1.2f));
            for (int i = 0; i < count; i++) {
                double angle = Math.random() * Math.PI * 2;
                double speed = (double) radius / FUSE * 1.4;
                spawn(level, x, y, z, FUSE, Math.cos(angle) * speed, Math.sin(angle) * speed);
            }
        }
    }

    static void stab(ServerLevel level, BlockPos target) {
        double x = target.getX() + 0.5, z = target.getZ() + 0.5;
        if (level.getBlockState(target).is(Blocks.BEDROCK)) {
            burst(level, x, target.getY() + 1, z, 20);
            return;
        }
        int minY = level.getMinY();
        for (int y = level.getMaxY(); y >= minY; y--) {
            BlockState state = level.getBlockState(new BlockPos(target.getX(), y, target.getZ()));
            if (state.isAir()) continue;
            if (resistant(state)) {
                burst(level, x, y + 1, z, count(y - minY));
                return;
            }
            if (y - 1 >= minY) {
                BlockState below = level.getBlockState(new BlockPos(target.getX(), y - 1, target.getZ()));
                if (resistant(below) && !below.is(Blocks.BEDROCK)) {
                    burst(level, x, y, z, count(y - 1 - minY));
                    return;
                }
            }
            burst(level, x, y, z, 2);
        }
    }

    private static boolean resistant(BlockState state) {
        return state.getBlock().getExplosionResistance() >= 600.0f;
    }

    private static int count(int levelsBelow) {
        return Math.min(levelsBelow > 0 ? levelsBelow * 2 : 64, 80);
    }

    private static void burst(ServerLevel level, double x, double y, double z, int amount) {
        for (int i = 0; i < amount; i++) {
            PrimedTnt tnt = new PrimedTnt(level, x, y, z, null);
            tnt.setFuse(0);
            level.addFreshEntity(tnt);
        }
    }

    private static void spawn(ServerLevel level, double x, double y, double z, int fuse, double vx, double vz) {
        PrimedTnt tnt = new PrimedTnt(level, x, y, z, null);
        tnt.setFuse(fuse);
        tnt.setDeltaMovement(vx, -0.03, vz);
        level.addFreshEntity(tnt);
    }
}
