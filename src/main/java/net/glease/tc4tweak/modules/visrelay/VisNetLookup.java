package net.glease.tc4tweak.modules.visrelay;

import java.lang.ref.WeakReference;
import java.util.ArrayList;

import gnu.trove.set.hash.TLongHashSet;
import thaumcraft.api.visnet.TileVisNode;

/**
 * Faster drop-in replacement for VisNetHandler.findClosestNodes (O(1) visited set + fewer allocations).
 */
public class VisNetLookup {
    // VisNetHandler.inRange but zero alloc
    private static float inRange(int x1, int y1, int z1, int x2, int y2, int z2, int range) {
        float dx = x1 - x2;
        float dy = y1 - y2;
        float dz = z1 - z2;
        float distance = dx * dx + dy * dy + dz * dz;
        return distance > range * range ? -1 : distance;
    }

    // Same 26/12/26 bit packing as modern BlockPos.toLong() avoiding a WorldCoordinates allocation per node
    private static long pack(int x, int y, int z) {
        return ((long) x & 0x3FFFFFF) << 38 | ((long) z & 0x3FFFFFF) << 12 | (y & 0xFFF);
    }

    public static ArrayList<Object[]> findClosestNodes(TileVisNode target, TileVisNode parent, ArrayList<Object[]> in) {
        findClosestNodes(target, parent, in, new TLongHashSet());
        return in;
    }

    private static void findClosestNodes(TileVisNode target, TileVisNode parent, ArrayList<Object[]> in, TLongHashSet visited) {
        if (visited.size() > 512 || !visited.add(pack(parent.xCoord, parent.yCoord, parent.zCoord))) return;
        for (WeakReference<TileVisNode> ref : parent.getChildren()) {
            TileVisNode child = ref.get();
            if (child != null && !child.equals(target) && !child.equals(parent)) {
                float r2 = inRange(child.xCoord, child.yCoord, child.zCoord, target.xCoord, target.yCoord, target.zCoord, target.getRange());
                if (r2 > 0) in.add(new Object[]{child, r2});
                findClosestNodes(target, child, in, visited);
            }
        }
    }
}
