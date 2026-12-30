package familyworld.skill;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractCrystalClusterBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;

/** A crystal that sends up sparkles, so players can spot it from far away. */
final class RareCrystalBlock extends AbstractCrystalClusterBlock {
	RareCrystalBlock(BlockBehaviour.Properties properties) {
		super(12.0F, 10.0F, properties);
	}

	@Override
	public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
		if (random.nextInt(3) != 0) return;
		level.addParticle(ParticleTypes.END_ROD, pos.getX() + 0.2 + random.nextDouble() * 0.6, pos.getY() + 0.5 + random.nextDouble() * 0.5,
				pos.getZ() + 0.2 + random.nextDouble() * 0.6, 0, 0.04 + random.nextDouble() * 0.05, 0);
	}
}
