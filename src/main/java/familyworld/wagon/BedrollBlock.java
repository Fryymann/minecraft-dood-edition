package familyworld.wagon;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.StrawBedBlock;

/** Sleeps like a straw bed: it skips the night and leaves your respawn point alone. But it lasts until the camp is packed up. */
final class BedrollBlock extends StrawBedBlock {
	BedrollBlock(Properties properties) {
		super(properties);
	}

	@Override
	protected void destroyOnLeave(Level level, BlockPos pos) { }
}
