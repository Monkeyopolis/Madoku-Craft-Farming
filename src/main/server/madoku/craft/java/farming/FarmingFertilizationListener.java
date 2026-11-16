package madoku.craft.java.farming;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;

/** Receives notifications after a Farming fertilization succeeds on the server. */
@FunctionalInterface
public interface FarmingFertilizationListener {
	void onFertilized(ServerPlayer player, ServerLevel level, BlockPos soilPos, ItemStack stack);
}
