package net.astrum.helper;

import net.astrum.helper.core.diag.Atlases;
import net.astrum.helper.core.diag.Shrink;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShrinkTest {

    @Test
    void factorFitsLargestSide() {
        assertEquals(2, Shrink.factor(256, 2560, 2048));
        assertEquals(4, Shrink.factor(736, 672, 256));
        assertEquals(1, Shrink.factor(128, 64, 128));
        assertEquals(16, Shrink.factor(1, 130, 16));
    }

    @Test
    void averagesWeightedByAlpha() {
        // Половина квадрата — прозрачная: цвет берётся только у видимых точек, прозрачность — средняя.
        int[][] img = {{0xFFFF0000, 0x00000000}, {0xFFFF0000, 0x00000000}};
        int p = Shrink.pixel((x, y) -> img[y][x], 2, 2, 0, 0, 2);
        assertEquals(0x80, p >>> 24);
        assertEquals(0xFF0000, p & 0xFFFFFF);
        assertEquals(0, Shrink.pixel((x, y) -> 0, 2, 2, 0, 0, 2));
    }

    @Test
    void thinStripStaysInBounds() {
        // Полоска в одну точку шириной: квадрат 8×8 не должен выходить за картинку (так упал атлас gui на стенде).
        int p = Shrink.pixel((x, y) -> {
            if (x != 0 || y < 0 || y >= 130) throw new IllegalArgumentException(x + "," + y);
            return 0xFF102030;
        }, 1, 130, 0, 16, 8);
        assertEquals(0xFF102030, p);
    }

    @Test
    void atlasesDescribe() {
        Atlases.stitched("minecraft:textures/atlas/items.png", 4096, 4096, 3000, 4096, 128, 77);
        Map<String, Object> d = Atlases.describe();
        assertEquals(4096, d.get("max"));
        assertTrue(String.valueOf(d.get("atlases")).contains("уменьшено 77 до 128"));
        assertEquals(77, Atlases.shrunk());
        assertEquals(128, Atlases.cap());
    }
}
