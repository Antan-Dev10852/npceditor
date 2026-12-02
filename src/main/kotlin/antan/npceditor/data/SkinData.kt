package antan.npceditor.data

import net.minecraft.nbt.NbtCompound

class SkinData {
    var enabled = false
    var source = ""
    var reference = ""
    var slim = false
    var png: ByteArray = ByteArray(0)

    fun copy(): SkinData = fromNbt(toNbt())

    fun toNbt(): NbtCompound {
        val nbt = NbtCompound()
        nbt.putBoolean("enabled", enabled)
        nbt.putString("source", source)
        nbt.putString("reference", reference)
        nbt.putBoolean("slim", slim)
        nbt.putByteArray("png", png)
        return nbt
    }

    companion object {
        fun fromNbt(nbt: NbtCompound): SkinData {
            val s = SkinData()
            s.enabled = nbt.getBoolean("enabled")
            s.source = nbt.getString("source")
            s.reference = nbt.getString("reference")
            s.slim = nbt.getBoolean("slim")
            s.png = nbt.getByteArray("png")
            return s
        }
    }
}
