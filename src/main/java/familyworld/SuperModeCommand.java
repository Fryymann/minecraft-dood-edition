package familyworld;

import java.util.Collection;

import com.mojang.brigadier.builder.LiteralArgumentBuilder;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** /supermode grant|revoke &lt;players&gt; */
final class SuperModeCommand {
	private SuperModeCommand() { }

	static void initialize() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> dispatcher.register(
				Commands.literal("supermode")
						.requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
						.then(change("grant", true))
						.then(change("revoke", false))));
	}

	private static LiteralArgumentBuilder<CommandSourceStack> change(String name, boolean unlocked) {
		return Commands.literal(name).then(Commands.argument("players", EntityArgument.players()).executes(context -> {
			Collection<ServerPlayer> players = EntityArgument.getPlayers(context, "players");
			for (ServerPlayer player : players) {
				player.setAttached(SuperMode.UNLOCKED_TIER, unlocked ? 1 : 0);
				if (!unlocked) SuperMode.powerDown(player);
				context.getSource().sendSuccess(() -> Component.translatable(
						unlocked ? "command.familyworld.granted" : "command.familyworld.revoked", player.getDisplayName()), true);
			}
			return players.size();
		}));
	}
}
