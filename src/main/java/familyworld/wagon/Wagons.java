package familyworld.wagon;

import java.util.List;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import familyworld.FamilyWorld;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandPermissionLevels;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.BooleanArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Util;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** The wagon's entity type, and the commands: /wagon create, /wagon solo and /wagon remove. */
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

	/** What the wagon's menu shows. Registered here for the same reason. */
	static final AttachmentType<WagonView> VIEW = AttachmentRegistry.create(FamilyWorld.id("wagon_view"),
			b -> b.syncWith(WagonView.CODEC, AttachmentSyncPredicate.all()));

	private Wagons() { }

	public static void initialize() {
		WagonData.initialize();
		Camp.initialize();
		PayloadTypeRegistry.clientboundPlay().register(OpenWagonPayload.TYPE, OpenWagonPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(WagonActionPayload.TYPE, WagonActionPayload.CODEC);
		ServerPlayNetworking.registerGlobalReceiver(WagonActionPayload.TYPE, (payload, context) -> {
			if (context.player().level().getEntity(payload.wagon()) instanceof Wagon wagon) wagon.act(context.player(), payload.action());
		});
		CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> dispatcher.register(Commands.literal("wagon")
				.requires(Commands.hasPermission(CommandPermissionLevels.LEVEL_GAMEMASTERS))
				.then(Commands.literal("create").executes(Wagons::create))
				.then(Commands.literal("solo").then(Commands.argument("allowed", BooleanArgument.bool()).executes(Wagons::solo)))
				.then(Commands.literal("remove").executes(Wagons::remove))));
	}

	/** The world only has one wagon, so this brings it here with everything in it if there already is one. */
	private static int create(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
		ServerPlayer player = context.getSource().getPlayerOrException();
		if (player.level().dimension() != Level.OVERWORLD) {
			context.getSource().sendFailure(Component.translatable("command.familyworld.wagon.overworld"));
			return 0;
		}
		List<? extends Wagon> old = player.level().getEntities(WAGON, w -> true);
		WagonData data = clear(context);
		// In front of the player, side on, or right where they stand if there is no room.
		Trail.Step spot = Trail.ground(player.level(), player.position().add(Vec3.directionFromRotation(0, player.getYRot()).scale(7)));
		Vec3 at = spot == null || spot.kind() != Trail.Kind.LAND || Math.abs(spot.pos().y - player.getY()) > 1.5 ? player.position() : spot.pos();
		Wagon wagon = new Wagon(WAGON, player.level());
		wagon.place(at, player.getYRot() - 90);
		wagon.setLeader(player);
		if (!old.isEmpty()) wagon.takeRaftFrom(old.getFirst());
		data.setWagon(wagon.getUUID());
		data.setPlace(new WagonData.Place(at, wagon.getYRot()));
		player.level().addFreshEntity(wagon);
		context.getSource().sendSuccess(() -> Component.translatable("command.familyworld.wagon.created"), false);
		return 1;
	}

	private static int solo(CommandContext<CommandSourceStack> context) {
		boolean allowed = BooleanArgument.getBool(context, "allowed");
		WagonData.get(context.getSource().getServer()).setSolo(allowed);
		context.getSource().sendSuccess(() -> Component.translatable(allowed ? "command.familyworld.wagon.solo" : "command.familyworld.wagon.not_solo"), true);
		return 1;
	}

	private static int remove(CommandContext<CommandSourceStack> context) {
		if (WagonData.get(context.getSource().getServer()).place() == null) {
			context.getSource().sendFailure(Component.translatable("command.familyworld.wagon.none"));
			return 0;
		}
		// An id no wagon has, so one that is far away removes itself when someone gets there.
		clear(context).setWagon(Util.NIL_UUID);
		context.getSource().sendSuccess(() -> Component.translatable("command.familyworld.wagon.removed"), true);
		return 1;
	}

	/** Takes away the wagon and its camp. What is stored in it is kept for the next one. */
	private static WagonData clear(CommandContext<CommandSourceStack> context) {
		ServerLevel level = context.getSource().getServer().overworld();
		WagonData data = WagonData.get(level.getServer());
		Camp.packUp(level, data);
		data.setPlace(null);
		List.copyOf(level.getEntities(WAGON, wagon -> true)).forEach(Wagon::discard);
		return data;
	}
}
