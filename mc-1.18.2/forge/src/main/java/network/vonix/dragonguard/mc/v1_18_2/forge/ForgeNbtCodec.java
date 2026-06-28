package network.vonix.dragonguard.mc.v1_18_2.forge;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/**
 * Codec between a Minecraft {@link CompoundTag} and a {@code byte[]} blob
 * suitable for the opaque {@code nbtBlob} field of
 * {@link network.vonix.dragonguard.core.api.DragonAdapter.DragonSnapshot}.
 *
 * <p>Wire format: gzip-compressed NBT, identical to vanilla level.dat / region NBT,
 * via {@link NbtIo#writeCompressed(CompoundTag, java.io.OutputStream)} and
 * {@link NbtIo#readCompressed(java.io.InputStream)}.
 */
public final class ForgeNbtCodec {

    private ForgeNbtCodec() {}

    /** Encode a CompoundTag as gzip-compressed NBT bytes. */
    public static byte[] encode(CompoundTag tag) {
        if (tag == null) return new byte[0];
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream();
             DataOutputStream dos = new DataOutputStream(baos)) {
            NbtIo.writeCompressed(tag, dos);
            return baos.toByteArray();
        } catch (IOException ioe) {
            throw new RuntimeException("Failed to encode NBT", ioe);
        }
    }

    /** Decode gzip-compressed NBT bytes back into a CompoundTag. */
    public static CompoundTag decode(byte[] blob) {
        if (blob == null || blob.length == 0) return new CompoundTag();
        try (ByteArrayInputStream bais = new ByteArrayInputStream(blob);
             DataInputStream dis = new DataInputStream(bais)) {
            return NbtIo.readCompressed(dis);
        } catch (IOException ioe) {
            throw new RuntimeException("Failed to decode NBT (" + blob.length + " bytes)", ioe);
        }
    }
}
