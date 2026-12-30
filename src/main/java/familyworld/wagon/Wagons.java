package familyworld.wagon;

import java.util.List;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import familyworld.FamilyWorld;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.IntegerArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.phys.Vec3;

/** The wagon's entity type, and the test commands: /wagon create, /wagon weight &lt;0-100&gt; and /wagon remove. */
public final class Wagons {
	private static final ResourceKey<EntityType<?>> KEY = ResourceKey.create(Registries.ENTITY_TYPE, FamilyWorld.id("wagon"));
	public static final EntityType<Wagon> WAGON = Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY,
			EntityType.Builder.<Wagon>of(Wagon::new, MobCategory.MISC).sized(3, 3.4F).fireImmune().noLootTable()
					.clientTrackingRange(10).updateInterval(1).build(KEY));

	/**
	 * The blocks players have to clear, nearest first. They light up for everyone.
	 * Registered here and not in Wagon, which loads too late for the game to agree on it with players who join.
	 */
	static final AttachmentType<List<BlockPos>> IN_THE_WAY = AttachmentRegistry.create(FamilyWorld.id("wagon_in_the_way"),
			b -> b.syncWith(BlockPos.STREAM_CODEC.apply(ByteBufCodecs.list(Wagon.MOST_LIT)), AttachmentSyncPredicate.all()));

	private Wagons() { }

	public static void initialize() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> dispatcher.register(Commands.literal("wagon")
				.requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
				.then(Commands.literal("create").executes(Wagons::create))
				.then(Commands.literal("weight").then(Commands.argument("percent", IntegerArgument.integer(0, 100)).executes(Wagons::weight)))
				.then(Commands.literal("remove").executes(Wagons::remove))));
	}

	private static int create(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		ServerPlayer player = context.getSource().getPlayerOrException();
		loaded(context).forEach(Wagon::discard);
		// In front of the player, side on, or right where they stand if there is no room.
		Trail.Step spot = Trail.ground(player.level(), player.position().add(Vec3.directionFromRotation(0, player.getYRot()).scale(7)));
		Vec3 at = spot == null || spot.kind() != Trail.Kind.LAND || Math.abs(spot.pos().y - player.getY()) > 1.5 ? player.position() : spot.pos();
		Wagon wagon = new Wagon(WAGON, player.level());
		wagon.place(at, player.getYRot() - 90);
		wagon.setLeader(player);
		player.level().addFreshEntity(wagon);
		context.getSource().sendSuccess(() -> Component.translatable("command.familyworld.wagon.created"), false);
		return 1;
	}

	private static int weight(CommandContext<CommandSourceStack> context) {
		int percent = IntegerArgument.getInteger(context, "percent");
		List<? extends Wagon> wagons = loaded(context);
		wagons.forEach(wagon -> wagon.setWeight(percent));
		return report(context, wagons.size(), Component.translatable("command.familyworld.wagon.weight", percent));
	}

	private static int remove(CommandContext<CommandSourceStack> context) {
		List<? extends Wagon> wagons = loaded(context);
		wagons.forEach(Wagon::discard);
		return report(context, wagons.size(), Component.translatable("command.familyworld.wagon.removed"));
	}

	private static int report(CommandContext<CommandSourceStack> context, int count, Component done) {
		if (count == 0) context.getSource().sendFailure(Component.translatable("command.familyworld.wagon.none"));
		else context.getSource().sendSuccess(() -> done, false);
		return count;
	}

	private static List<? extends Wagon> loaded(CommandContext<CommandSourceStack> context) {
		return context.getSource().getLevel().getEntities(WAGON, wagon -> true);
	}
}
