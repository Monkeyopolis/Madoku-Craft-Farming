package madoku.craft.mixin.farming;

import net.minecraft.client.renderer.LevelRenderer;
import org.spongepowered.asm.mixin.Mixin;

/** Kept as a compatibility anchor; world rendering is registered through Fabric's 1.21.1 event API. */
@Mixin(LevelRenderer.class)
public abstract class LevelRendererMixin {
}
