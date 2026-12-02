package dev.swarmskin;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

public class SwarmSkinClient implements ClientModInitializer {
	public static KeyBinding toggleKey;

	@Override
	public void onInitializeClient() {
		toggleKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
				"key.swarmskin.toggle",
				InputUtil.Type.KEYSYM,
				GLFW.GLFW_KEY_V,
				"key.categories.swarmskin"));

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			while (toggleKey.wasPressed()) {
				if (client.player == null) continue;
				boolean on = SwarmState.toggle();
				client.player.sendMessage(Text.literal(on ? "Swarm: on" : "Swarm: off"), true);
			}
			SwarmState.tick(client);
		});
	}
}
