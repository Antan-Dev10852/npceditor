package antan.npceditor.client

import net.minecraft.nbt.NbtCompound

object DraftRecovery {
    var draft: NbtCompound? = null
        private set
    var isNew = false
        private set

    fun store(nbt: NbtCompound, new: Boolean) {
        draft = nbt
        isNew = new
    }

    fun clear() {
        draft = null
        isNew = false
    }
}
