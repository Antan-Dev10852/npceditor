package antan.npceditor.network

import antan.npceditor.NpcEditorMod
import net.minecraft.nbt.NbtCompound
import net.minecraft.network.RegistryByteBuf
import net.minecraft.network.codec.PacketCodec
import net.minecraft.network.codec.PacketCodecs
import net.minecraft.network.packet.CustomPayload
import net.minecraft.util.Identifier

data class EditorStatePayload(val data: NbtCompound, val open: Boolean) : CustomPayload {
    override fun getId(): CustomPayload.Id<out CustomPayload> = TYPE

    companion object {
        val TYPE: CustomPayload.Id<EditorStatePayload> =
            CustomPayload.Id(Identifier.of(NpcEditorMod.MOD_ID, "editor_state"))

        val CODEC: PacketCodec<RegistryByteBuf, EditorStatePayload> = PacketCodec.tuple(
            PacketCodecs.NBT_COMPOUND, EditorStatePayload::data,
            PacketCodecs.BOOL, EditorStatePayload::open,
            ::EditorStatePayload
        )
    }
}

data class ActionPayload(val action: String, val data: NbtCompound) : CustomPayload {
    override fun getId(): CustomPayload.Id<out CustomPayload> = TYPE

    companion object {
        val TYPE: CustomPayload.Id<ActionPayload> =
            CustomPayload.Id(Identifier.of(NpcEditorMod.MOD_ID, "action"))

        val CODEC: PacketCodec<RegistryByteBuf, ActionPayload> = PacketCodec.tuple(
            PacketCodecs.STRING, ActionPayload::action,
            PacketCodecs.NBT_COMPOUND, ActionPayload::data,
            ::ActionPayload
        )
    }
}

data class CatalogPayload(val data: NbtCompound) : CustomPayload {
    override fun getId(): CustomPayload.Id<out CustomPayload> = TYPE

    companion object {
        val TYPE: CustomPayload.Id<CatalogPayload> =
            CustomPayload.Id(Identifier.of(NpcEditorMod.MOD_ID, "catalog"))

        val CODEC: PacketCodec<RegistryByteBuf, CatalogPayload> = PacketCodec.tuple(
            PacketCodecs.NBT_COMPOUND, CatalogPayload::data,
            ::CatalogPayload
        )
    }
}
