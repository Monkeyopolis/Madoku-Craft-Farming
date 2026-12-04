package madoku.craft.mixin.farming;

import madoku.craft.java.core.data.ChunkDataAPIManager;
import madoku.craft.java.farming.FarmingAPIManager;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ItemStack.class)
public abstract class ItemStackFarmingMixin {
	@Unique
	private int madokuCraft$preUseOnCount = -1;

	@Unique
	private BlockState madokuCraft$preUseOnClickedState;

	@Inject(method = "useOn", at = @At("HEAD"), cancellable = true)
	private void madokuCraft$handleFarmingItemUse(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
		ItemStack stack = (ItemStack) (Object) this;
		if (!FarmingAPIManager.isEnabled() || context == null || stack.isEmpty()) {
			return;
		}

		Level level = context.getLevel();
		if (level == null) {
			return;
		}

		BlockPos pos = context.getClickedPos();
		if (pos == null) {
			return;
		}

		if (FarmingAPIManager.isCropPlantItem(stack)) {
			madokuCraft$preUseOnCount = stack.getCount();
			madokuCraft$preUseOnClickedState = level.getBlockState(pos);
		}

			BlockState state = level.getBlockState(pos);
			if (stack.is(Items.BONE_MEAL)
				&& FarmingAPIManager.isManagedCrop(state)
				&& !FarmingAPIManager.usesVanillaGrowth(state)) {
				cir.setReturnValue(InteractionResult.FAIL);
				return;
			}

			ServerLevel serverLevel = level instanceof ServerLevel ? (ServerLevel) level : null;

			if (stack.is(Items.BONE_MEAL) && FarmingAPIManager.isFarmingSoil(state)) {
				if (serverLevel != null && FarmingAPIManager.isFertilized(serverLevel, pos)) {
				if (context.getPlayer() != null) {
						context.getPlayer().displayClientMessage(Component.literal("Soil is already fertilized."), true);
				}
				cir.setReturnValue(InteractionResult.FAIL);
				return;
			}

			if (level.isClientSide()) {
				cir.setReturnValue(InteractionResult.SUCCESS);
				return;
			}

			madokuCraft$consumeOneItem(context.getPlayer(), stack);
			FarmingAPIManager.fertilizeSoil((ServerLevel) level, pos);
			FarmingAPIManager.syncPlotFromSoil((ServerLevel) level, pos, true);
			if (context.getPlayer() instanceof ServerPlayer serverPlayer) {
				FarmingAPIManager.notifyFertilized(serverPlayer, (ServerLevel) level, pos, stack);
			}
			level.playSound(null, pos, SoundEvents.BONE_MEAL_USE, SoundSource.BLOCKS, 1.0F, 1.0F);
			cir.setReturnValue(InteractionResult.SUCCESS);
			return;
		}

	}

	@Unique
	private static void madokuCraft$consumeOneItem(Player player, ItemStack stack) {
		if (stack == null || stack.isEmpty()) {
			return;
		}
		if (player != null && player.getAbilities().instabuild) {
			return;
		}
		stack.shrink(1);
	}

	@Unique
	private static BlockPos madokuCraft$getCropPlantingSoilPos(UseOnContext context) {
		if (context == null) {
			return null;
		}
		BlockPos clickedPos = context.getClickedPos();
		Direction face = context.getClickedFace();
		if (clickedPos == null || face == null) {
			return null;
		}
		return clickedPos.relative(face).below();
	}

	@Inject(method = "useOn", at = @At("RETURN"))
	private void madokuCraft$trackCropPlanting(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
		ItemStack stack = (ItemStack) (Object) this;
		if (!FarmingAPIManager.isEnabled() || context == null) {
			madokuCraft$preUseOnCount = -1;
			madokuCraft$preUseOnClickedState = null;
			return;
		}
		boolean cropPlantAttempt = madokuCraft$preUseOnCount >= 0;
		if (!cropPlantAttempt) {
			madokuCraft$preUseOnCount = -1;
			madokuCraft$preUseOnClickedState = null;
			return;
		}

		InteractionResult result = cir.getReturnValue();
		if (result == null || !result.consumesAction()) {
			madokuCraft$restoreUseOnCount(stack);
			madokuCraft$preUseOnCount = -1;
			madokuCraft$preUseOnClickedState = null;
			return;
		}

		Level level = context.getLevel();
		if (!(level instanceof ServerLevel serverLevel)) {
			madokuCraft$preUseOnCount = -1;
			madokuCraft$preUseOnClickedState = null;
			return;
		}

		BlockPos clickedPos = context.getClickedPos();
		Direction clickedFace = context.getClickedFace();
		if (clickedPos == null || clickedFace == null) {
			madokuCraft$preUseOnCount = -1;
			madokuCraft$preUseOnClickedState = null;
			return;
		}

		BlockPos adjacentCropPos = clickedPos.relative(clickedFace);
		BlockState adjacentCropState = level.getBlockState(adjacentCropPos);
		BlockPos cropPos = adjacentCropPos;
		BlockState cropState = adjacentCropState;
		boolean managed = FarmingAPIManager.isManagedCrop(cropState);
		if (!managed
			&& madokuCraft$preUseOnClickedState != null
			&& madokuCraft$preUseOnClickedState.canBeReplaced()) {
			BlockState clickedCropState = level.getBlockState(clickedPos);
			if (FarmingAPIManager.isManagedCrop(clickedCropState)) {
				cropPos = clickedPos;
				cropState = clickedCropState;
				managed = true;
			}
		}
		if (!managed) {
			madokuCraft$preUseOnCount = -1;
			madokuCraft$preUseOnClickedState = null;
			return;
		}

		// Keep the marker on vertical crop segments. Their source segment must not
		// count as harvested material, while grown segments remain unmarked and
		// eligible. Other managed crops remove the marker because their configured
		// harvest path owns the resulting drops.
		if (FarmingAPIManager.isVerticalCrop(cropState)) {
			if (context.getPlayer() instanceof ServerPlayer) {
				ChunkDataAPIManager.recordPlayerPlacedBlock(serverLevel, cropPos);
			}
		} else {
			ChunkDataAPIManager.removePlayerPlacedBlock(serverLevel, cropPos);
		}
		FarmingAPIManager.trackCrop(serverLevel, cropPos, cropState);
		madokuCraft$preUseOnCount = -1;
		madokuCraft$preUseOnClickedState = null;
	}

	@Unique
	private void madokuCraft$restoreUseOnCount(ItemStack stack) {
		if (stack != null && madokuCraft$preUseOnCount >= 0) {
			stack.setCount(madokuCraft$preUseOnCount);
		}
	}
}

