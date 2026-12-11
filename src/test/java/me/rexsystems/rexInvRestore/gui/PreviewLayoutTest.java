package me.rexsystems.rexInvRestore.gui;

import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PreviewLayoutTest {

    @Test
    void everyInventorySlotIsShownExactlyOnce() {
        Set<Integer> seen = new HashSet<>();
        for (int slot = 0; slot <= PreviewLayout.LAST_ITEM_SLOT; slot++) {
            int index = PreviewLayout.inventoryIndex(slot);
            assertTrue(index >= 0 && index <= 40, "slot " + slot);
            assertTrue(seen.add(index), "index " + index + " shown twice");
        }
        assertEquals(41, seen.size());
    }

    @Test
    void hotbarSitsUnderMainStorage() {
        assertEquals(9, PreviewLayout.inventoryIndex(0));
        assertEquals(35, PreviewLayout.inventoryIndex(26));
        assertEquals(0, PreviewLayout.inventoryIndex(27));
        assertEquals(8, PreviewLayout.inventoryIndex(35));
    }

    @Test
    void equipmentRowGoesHelmetToOffhand() {
        assertEquals(39, PreviewLayout.inventoryIndex(PreviewLayout.HELMET));
        assertEquals(36, PreviewLayout.inventoryIndex(PreviewLayout.BOOTS));
        assertEquals(40, PreviewLayout.inventoryIndex(PreviewLayout.OFFHAND));
        assertEquals(-1, PreviewLayout.inventoryIndex(41));
        assertEquals(-1, PreviewLayout.inventoryIndex(53));
    }
}
