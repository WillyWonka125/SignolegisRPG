package io.github.willywonka125.SignolegisRPG.quests.editor;

import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;

/** One target place of a template: where it is and what kind (the draft's shownTarget). */
class TownMenu extends EditorMenu {

	TownMenu(QuestEditor editor, Player player) {
		super(editor, player, 54, "Target place");
	}

	@Override
	protected void draw() {
		QuestDraft d = draft();
		if (d == null) {
			return;
		}
		inv.clear();
		new TemplatePage(this).drawTarget(d);
		backButton();
	}

	@Override
	public void handleClick(HumanEntity who, int slot, ClickType click) {
		QuestDraft d = draft();
		if (d == null) {
			return;
		}
		if (slot == BACK_SLOT) {
			new PlacesMenu(editor, player).show();
		} else {
			new TemplatePage(this).clickTarget(d, slot, click);
		}
	}
}
