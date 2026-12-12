package net.glease.tc4tweak.modules.visrelay;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.HashMap;

import gnu.trove.set.hash.TLongHashSet;
import net.minecraft.world.World;
import thaumcraft.api.WorldCoordinates;
import thaumcraft.api.visnet.TileVisNode;
import thaumcraft.api.visnet.VisNetHandler;

/**
 * Faster drop-in replacements for VisNetHandler.findClosestNodes and calculateNearbyNodes (O(1) visited set + fewer allocations).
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

    public static void calculateNearbyNodes(World world, int x, int y, int z) {
        HashMap<WorldCoordinates, WeakReference<TileVisNode>> sourcelist = VisNetHandler.sources.get(world.provider.dimensionId);
        if (sourcelist == null) return;

        ArrayList<WeakReference<TileVisNode>> cn = new ArrayList<>();
        for (WeakReference<TileVisNode> root : sourcelist.values()) {
            if (!VisNetHandler.isNodeValid(root)) continue;
            TileVisNode source = root.get();
            ClosestNodeSearch search = new ClosestNodeSearch(x, y, z);
            search.offer(source, inRange(x, y, z, source.xCoord, source.yCoord, source.zCoord, source.getRange()));
            search.visitChildren(source);
            if (search.closest != null) cn.add(new WeakReference<>(search.closest));
        }
        SetParentHelper.nearbyNodes.put(new WorldCoordinates(x, y, z, world.provider.dimensionId), cn);
    }

    // VisNetHandler.getAllChildren + result loop
    private static class ClosestNodeSearch {
        final int x, y, z;
        TileVisNode closest;
        float dist = Float.MAX_VALUE;

        ClosestNodeSearch(int x, int y, int z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        void offer(TileVisNode node, float d) {
            if (d > 0 && d < dist) {
                dist = d;
                closest = node;
            }
        }

        void visitChildren(TileVisNode parent) {
            for (WeakReference<TileVisNode> ref : parent.getChildren()) {
                TileVisNode child = ref.get();
                if (child != null && child.getWorldObj() != null && VisNetHandler.isChunkLoaded(child.getWorldObj(), child.xCoord, child.zCoord)) {
                    offer(child, inRange(child.xCoord, child.yCoord, child.zCoord, x, y, z, child.getRange()));
                    visitChildren(child);
                }
            }
        }
    }
}
