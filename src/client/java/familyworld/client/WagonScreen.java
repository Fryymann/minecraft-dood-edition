package familyworld.client;

import java.util.Locale;
import java.util.UUID;

import familyworld.wagon.Wagon;
import familyworld.wagon.WagonActionPayload;
import familyworld.wagon.WagonView;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/** What players can do with the wagon: open the storage, get a raft ready, rest, set up camp, and vote to move. */
public class WagonScreen extends Screen {
	private static final int WIDTH = 220;
	private static final int HEIGHT = 200;
	private static final int PAD = 10;
	private static final int INNER = WIDTH - 2 * PAD;
	private static final int HALF = (INNER - 4) / 2;
	private static final int RAFT_TOP = 82;
	private static final int MOVE_TOP = 150;

	private final LocalPlayer player;
	private final Wagon wagon;
	private Button storage;
	private Button raft;
	private Button rest;
	private Button camp;
	private Button move;
	private Button yes;
	private Button no;
	private int left;
	private int top;

	public WagonScreen(LocalPlayer player, Wagon wagon) {
		super(Component.translatable("screen.familyworld.wagon"));
		this.player = player;
		this.wagon = wagon;
	}

	@Override
	protected void init() {
		left = (width - WIDTH) / 2;
		top = (height - HEIGHT) / 2;
		storage = button(0, 32, INNER, Component.empty(), Wagon.Action.STORAGE);
		rest = button(0, 56, HALF, Component.translatable("screen.familyworld.wagon.rest"), Wagon.Action.REST);
		camp = button(HALF + 4, 56, HALF, Component.empty(), Wagon.Action.CAMP);
		raft = button(INNER - 76, RAFT_TOP + 14, 76, Component.translatable("screen.familyworld.wagon.raft"), Wagon.Action.RAFT);
		move = button(0, MOVE_TOP + 12, INNER, Component.empty(), Wagon.Action.MOVE);
		yes = button(0, MOVE_TOP + 22, HALF, Component.translatable("screen.familyworld.wagon.yes"), Wagon.Action.MOVE);
		no = button(HALF + 4, MOVE_TOP + 22, HALF, Component.empty(), Wagon.Action.STAY);
		update();
	}

	private Button button(int x, int y, int width, Component label, Wagon.Action action) {
		return addRenderableWidget(Button.builder(label, button -> {
			ClientPlayNetworking.send(new WagonActionPayload(wagon.getId(), action));
			// What happens next is out in the world, or told in a message this screen would cover.
			if (action == Wagon.Action.CAMP) onClose();
		}).bounds(left + PAD + x, top + y, width, 20).build());
	}

	@Override
	public void tick() {
		super.tick();
		if (wagon.isRemoved() || !player.isAlive() || !player.position().closerThan(wagon.position(), Wagon.MENU_DISTANCE)) onClose();
		else update();
	}

	private void update() {
		WagonView view = wagon.view();
		UUID me = player.getUUID();
		boolean leading = view.leader().filter(me::equals).isPresent();
		storage.setMessage(Component.translatable("screen.familyworld.wagon.storage", view.load()));
		camp.setMessage(Component.translatable(view.camped() ? "screen.familyworld.wagon.in_camp" : "screen.familyworld.wagon.camp"));
		camp.active = !view.camped() && !wagon.isAfloat();
		rest.active = view.leader().isPresent() && !wagon.isAfloat();
		raft.active = canAddToRaft(view);
		raft.setVisible(!view.raftReady());

		move.setVisible(view.vote().isEmpty());
		move.active = !leading;
		move.setMessage(Component.translatable("screen.familyworld.wagon." + (view.leader().isEmpty() ? "move" : leading ? "leading" : "lead")));
		yes.setVisible(view.vote().isPresent());
		no.setVisible(view.vote().isPresent());
		view.vote().ifPresent(vote -> {
			yes.active = !vote.yes().contains(me);
			no.active = !vote.no().contains(me);
			no.setMessage(Component.translatable("screen.familyworld.wagon." + (vote.asker().equals(player.getPlainTextName()) ? "call_off" : "no")));
		});
	}

	private boolean canAddToRaft(WagonView view) {
		return view.logs() < Wagon.RAFT_LOGS && view.storedLogs() + Wagon.count(player.getInventory(), Wagon.LOG) > 0
				|| view.string() < Wagon.RAFT_STRING && view.storedString() + Wagon.count(player.getInventory(), Wagon.STRING) > 0;
	}

	@Override
	public void extractBackground(GuiGraphicsExtractor graphics) {
		super.extractBackground(graphics);
		graphics.fill(left, top, left + WIDTH, top + HEIGHT, MenuScreen.PANEL_COLOR);
		graphics.outline(left, top, WIDTH, HEIGHT, MenuScreen.EDGE_COLOR);
		graphics.fill(left + PAD, top + MOVE_TOP - 7, left + WIDTH - PAD, top + MOVE_TOP - 6, MenuScreen.EDGE_COLOR);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics) {
		super.extractRenderState(graphics);
		WagonView view = wagon.view();
		int x = left + PAD;
		graphics.text(font, title, x, top + 8, MenuScreen.TEXT);
		graphics.text(font, status(view), x, top + 19, MenuScreen.SOFT_TEXT);

		int y = top + RAFT_TOP;
		graphics.text(font, Component.translatable("screen.familyworld.wagon.raft_title"), x, y, MenuScreen.TEXT);
		amount(graphics, new ItemStack(Items.OAK_LOG), x, y + 16, view.logs(), Wagon.RAFT_LOGS);
		amount(graphics, new ItemStack(Items.STRING), x + 62, y + 16, view.string(), Wagon.RAFT_STRING);
		String hint = view.raftReady() ? "raft_ready" : canAddToRaft(view) ? "raft_source" : "raft_none";
		graphics.text(font, Component.translatable("screen.familyworld.wagon." + hint), x, y + 40, view.raftReady() ? MenuScreen.READY_COLOR : MenuScreen.SOFT_TEXT);

		view.vote().ifPresent(vote -> {
			long seconds = Math.max(0, (vote.ends() - player.level().getGameTime() + 19) / 20);
			graphics.text(font, Component.translatable("screen.familyworld.wagon.vote", vote.asker()), x, top + MOVE_TOP, MenuScreen.READY_COLOR);
			graphics.text(font, Component.translatable("screen.familyworld.wagon.votes", vote.yes().size(), vote.needed(), seconds), x, top + MOVE_TOP + 11, MenuScreen.TEXT);
		});
	}

	private void amount(GuiGraphicsExtractor graphics, ItemStack item, int x, int y, int have, int need) {
		graphics.fakeItem(item, x, y);
		graphics.text(font, have + "/" + need, x + 20, y + 4, have >= need ? MenuScreen.READY_COLOR : MenuScreen.TEXT);
	}

	private Component status(WagonView view) {
		if (view.camped()) return Component.translatable("screen.familyworld.wagon.status.camped");
		String key = "screen.familyworld.wagon.status." + view.status().name().toLowerCase(Locale.ROOT);
		return Component.translatable(key, view.status() == Wagon.Status.IN_THE_WAY ? wagon.inTheWay().size() : view.leaderName());
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
