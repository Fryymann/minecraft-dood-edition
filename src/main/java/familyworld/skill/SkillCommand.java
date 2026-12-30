package familyworld.skill;

import java.util.Collection;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** /skills show &lt;player&gt; and /skills rank &lt;players&gt; &lt;skill&gt; &lt;rank&gt; [level] */
public final class SkillCommand {
	private SkillCommand() { }

	public static void initialize() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> {
			var players = Commands.argument("players", EntityArgument.players());
			for (Skill skill : Skills.ALL) {
				players.then(Commands.literal(skill.id())
						.then(Commands.argument("rank", IntegerArgument.integer(1, SkillProgress.MAX_RANK))
								.executes(context -> rank(context, skill, 1))
								.then(Commands.argument("level", IntegerArgument.integer(1, SkillProgress.MAX_LEVEL))
										.executes(context -> rank(context, skill, IntegerArgument.getInteger(context, "level"))))));
			}
			dispatcher.register(Commands.literal("skills")
					.requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
					.then(Commands.literal("show").then(Commands.argument("player", EntityArgument.player()).executes(SkillCommand::show)))
					.then(Commands.literal("rank").then(players)));
		});
	}

	private static int show(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		ServerPlayer player = EntityArgument.getPlayer(context, "player");
		for (Skill skill : Skills.ALL) {
			SkillProgress progress = Skills.progress(player, skill);
			context.getSource().sendSuccess(() -> describe(player, skill, progress), false);
		}
		return Skills.ALL.size();
	}

	private static int rank(CommandContext<CommandSourceStack> context, Skill skill, int level) throws CommandSyntaxException {
		SkillProgress progress = new SkillProgress(IntegerArgument.getInteger(context, "rank"), level, 0);
		Collection<ServerPlayer> players = EntityArgument.getPlayers(context, "players");
		for (ServerPlayer player : players) {
			Skills.set(player, skill, progress);
			context.getSource().sendSuccess(() -> describe(player, skill, progress), true);
		}
		return players.size();
	}

	private static Component describe(ServerPlayer player, Skill skill, SkillProgress progress) {
		return Component.translatable("command.familyworld.skill", player.getDisplayName(), skill.label(), progress.rank(), progress.level());
	}
}
