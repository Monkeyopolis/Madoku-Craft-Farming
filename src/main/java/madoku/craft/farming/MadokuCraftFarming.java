package madoku.craft.farming;

import net.fabricmc.api.ModInitializer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class MadokuCraftFarming implements ModInitializer {
	public static final String MOD_ID = "madoku-craft-farming";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	@Override
	public void onInitialize() {
		LOGGER.info("Madoku Craft Farming initialized.");
	}
}
