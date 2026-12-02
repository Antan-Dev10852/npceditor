package antan.npceditor.item

import antan.npceditor.NpcEditorMod
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents
import net.minecraft.item.Item
import net.minecraft.item.ItemGroups
import net.minecraft.registry.Registries
import net.minecraft.registry.Registry
import net.minecraft.util.Identifier
import net.minecraft.util.Rarity

object ModItems {
    val NPC_EDITOR_WAND: Item = Registry.register(
        Registries.ITEM,
        Identifier.of(NpcEditorMod.MOD_ID, "npc_editor_wand"),
        NpcEditorWandItem(Item.Settings().maxCount(1).rarity(Rarity.EPIC))
    )

    fun register() {
        ItemGroupEvents.modifyEntriesEvent(ItemGroups.TOOLS).register { it.add(NPC_EDITOR_WAND) }
    }
}
