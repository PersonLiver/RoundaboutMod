package net.hydra.jojomod.mixin.brainstorm;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;


public class BrainstormStrand {
    public static final int LIFETIME = 2400;      // ticks, "a long time"
    public static final int STEP_INTERVAL = 10;   // ticks per block moved, so 2 blocks/second
    public static final int TRAIL_LENGTH = 8;

    private static final double SENSE_RANGE = 6.0;
    private static final int SENSE_INTERVAL = 20;
    private static final int CONTACT_INTERVAL = 5;
    private static final int CONTACT_COOLDOWN = 40;

    private static final DustParticleOptions BLOOD =
            new DustParticleOptions(new Vector3f(0.55F, 0.04F, 0.12F), 1.2F);

    private BlockPos pos;
    private Direction baseHeading;
    private boolean preferLeft = true;
    private int age = 0;
    private int stepTimer = 0;
    private int senseTimer = 0;
    private int stuck = 0;
    private final ArrayDeque<BlockPos> trail = new ArrayDeque<>();
    private final Map<Integer, Integer> lastContact = new HashMap<>();

    public BrainstormStrand(BlockPos start, Direction heading) {
        this.pos = start;
        this.baseHeading = heading;
    }

    /** Finds an air cell touching a surface at or near the given spot, or null. */
    public static BlockPos findStart(ServerLevel level, BlockPos around) {
        int[] offsets = {0, 1, -1, -2};
        for (int dy : offsets) {
            BlockPos c = around.above(dy);
            if (passable(level, c) && supported(level, c)) {
                return c;
            }
        }
        return null;
    }

    /** Returns false when the strand is gone. */
    public boolean tick(ServerLevel level, LivingEntity owner) {
        age++;
        if (age > LIFETIME) {
            fizzle(level);
            return false;
        }
        if (!level.isLoaded(pos)) {
            return true;
        }
        if (level.getFluidState(pos).is(FluidTags.WATER) || level.getFluidState(pos).is(FluidTags.LAVA)) {
            fizzle(level);
            return false;
        }

        if (++senseTimer >= SENSE_INTERVAL) {
            senseTimer = 0;
            senseTarget(level, owner);
        }
        if (++stepTimer >= STEP_INTERVAL) {
            stepTimer = 0;
            step(level);
        }
        if (age % CONTACT_INTERVAL == 0) {
            infectNearby(level, owner);
        }
        if (age % 4 == 0) {
            emitParticles(level);
        }
        return true;
    }

    public void fizzle(ServerLevel level) {
        level.sendParticles(ParticleTypes.POOF,
                pos.getX() + 0.5, pos.getY() + 0.4, pos.getZ() + 0.5, 8, 0.3, 0.3, 0.3, 0.02);
    }


    private void step(ServerLevel level) {
        if (tryMove(level, baseHeading) || tryClimb(level, baseHeading)) {
            stuck = 0;
            return;
        }
        // snake around: try one side, then the other
        Direction first = preferLeft ? baseHeading.getCounterClockWise() : baseHeading.getClockWise();
        Direction second = first.getOpposite();
        if (tryMove(level, first)) {
            stuck = 0;
            return;
        }
        if (tryMove(level, second)) {
            preferLeft = !preferLeft;
            stuck = 0;
            return;
        }
        if (++stuck >= 3) {
            baseHeading = baseHeading.getClockWise();
            stuck = 0;
        }
    }

    /** Move forward, or step down over an edge. */
    private boolean tryMove(ServerLevel level, Direction dir) {
        BlockPos fwd = pos.relative(dir);
        if (!passable(level, fwd)) {
            return false;
        }
        if (supported(level, fwd)) {
            moveTo(fwd);
            return true;
        }
        BlockPos down = fwd.below();
        if (passable(level, down) && supported(level, down)) {
            moveTo(down);
            return true;
        }
        return false;
    }

    /** Wall in front: scale it. */
    private boolean tryClimb(ServerLevel level, Direction dir) {
        if (passable(level, pos.relative(dir))) {
            return false;
        }
        BlockPos up = pos.above();
        if (passable(level, up)) {
            moveTo(up);
            return true;
        }
        return false;
    }

    private void moveTo(BlockPos to) {
        trail.addFirst(pos);
        while (trail.size() > TRAIL_LENGTH) {
            trail.removeLast();
        }
        pos = to;
    }

    private static boolean passable(ServerLevel level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        return s.getCollisionShape(level, p).isEmpty();
    }

    private static boolean supported(ServerLevel level, BlockPos p) {
        for (Direction d : Direction.values()) {
            BlockPos n = p.relative(d);
            if (!level.getBlockState(n).getCollisionShape(level, n).isEmpty()) {
                return true;
            }
        }
        return false;
    }


    /** Periodically turn toward the nearest bleeding mob. */
    private void senseTarget(ServerLevel level, LivingEntity owner) {
        double cx = pos.getX() + 0.5;
        double cz = pos.getZ() + 0.5;
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        AABB box = new AABB(pos).inflate(SENSE_RANGE);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box)) {
            if (e == owner || !e.isAlive() || !HemolysisEffect.canBleed(e)) {
                continue;
            }
            double d = e.distanceToSqr(cx, pos.getY() + 0.5, cz);
            if (d < bestDist) {
                bestDist = d;
                best = e;
            }
        }
        if (best == null) {
            return;
        }
        double dx = best.getX() - cx;
        double dz = best.getZ() - cz;
        if (Math.abs(dx) > 0.6 || Math.abs(dz) > 0.6) {
            if (Math.abs(dx) > Math.abs(dz)) {
                baseHeading = dx > 0 ? Direction.EAST : Direction.WEST;
            } else {
                baseHeading = dz > 0 ? Direction.SOUTH : Direction.NORTH;
            }
        }
    }

    private void infectNearby(ServerLevel level, LivingEntity owner) {
        AABB box = new AABB(pos).inflate(0.6);
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, box)) {
            if (e == owner || !e.isAlive() || !HemolysisEffect.canBleed(e)) {
                continue;
            }
            Integer last = lastContact.get(e.getId());
            if (last != null && age - last < CONTACT_COOLDOWN) {
                continue;
            }
            lastContact.put(e.getId(), age);
            HemolysisEffect.infectOrEscalate(e);
        }
        if (lastContact.size() > 32) {
            lastContact.clear();
        }
    }

    private void emitParticles(ServerLevel level) {
        for (BlockPos p : trail) {
            level.sendParticles(BLOOD, p.getX() + 0.5, p.getY() + 0.35, p.getZ() + 0.5,
                    1, 0.2, 0.15, 0.2, 0.0);
        }
        level.sendParticles(BLOOD, pos.getX() + 0.5, pos.getY() + 0.35, pos.getZ() + 0.5,
                3, 0.25, 0.2, 0.25, 0.0);
    }
}
