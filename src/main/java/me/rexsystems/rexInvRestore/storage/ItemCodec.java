package me.rexsystems.rexInvRestore.storage;

import org.bukkit.inventory.ItemStack;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;

/**
 * Turns an inventory into bytes and back. Every slot keeps its index, empty slots included.
 */
public final class ItemCodec {

    private static final int VERSION = 1;
    private static final int MAX_SLOTS = 64;
    private static final int MAX_SLOT_BYTES = 2_000_000;

    private ItemCodec() {
    }

    public static ItemStack[] copy(ItemStack[] contents) {
        if (contents == null) {
            return new ItemStack[0];
        }
        ItemStack[] copy = new ItemStack[contents.length];
        for (int slot = 0; slot < contents.length; slot++) {
            ItemStack stack = contents[slot];
            copy[slot] = isEmpty(stack) ? null : stack.clone();
        }
        return copy;
    }

    public static boolean isEmpty(ItemStack stack) {
        return stack == null || stack.getType().isAir() || stack.getAmount() <= 0;
    }

    public static int countItems(ItemStack[] contents) {
        if (contents == null) {
            return 0;
        }
        int total = 0;
        for (ItemStack stack : contents) {
            if (!isEmpty(stack)) {
                total += stack.getAmount();
            }
        }
        return total;
    }

    public static byte[] encode(ItemStack[] contents) throws IOException {
        ByteArrayOutputStream raw = new ByteArrayOutputStream();
        try (DataOutputStream out = new DataOutputStream(raw)) {
            out.writeInt(VERSION);
            int size = contents == null ? 0 : Math.min(contents.length, MAX_SLOTS);
            out.writeInt(size);
            for (int slot = 0; slot < size; slot++) {
                ItemStack stack = contents[slot];
                if (isEmpty(stack)) {
                    out.writeInt(-1);
                    continue;
                }
                byte[] data = stack.serializeAsBytes();
                out.writeInt(data.length);
                out.write(data);
            }
        }
        return raw.toByteArray();
    }

    public static ItemStack[] decode(byte[] blob) throws IOException {
        if (blob == null || blob.length == 0) {
            return new ItemStack[0];
        }
        try (DataInputStream in = new DataInputStream(new ByteArrayInputStream(blob))) {
            int version = in.readInt();
            if (version != VERSION) {
                throw new IOException("Unknown backup format version " + version);
            }
            int size = in.readInt();
            if (size < 0 || size > MAX_SLOTS) {
                throw new IOException("Unexpected inventory size " + size);
            }
            ItemStack[] contents = new ItemStack[size];
            for (int slot = 0; slot < size; slot++) {
                int length = in.readInt();
                if (length < 0) {
                    continue;
                }
                if (length > MAX_SLOT_BYTES) {
                    throw new IOException("Slot " + slot + " is too large");
                }
                byte[] data = in.readNBytes(length);
                if (data.length != length) {
                    throw new IOException("Slot " + slot + " was truncated");
                }
                contents[slot] = ItemStack.deserializeBytes(data);
            }
            return contents;
        }
    }
}
