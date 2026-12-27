package org.duckcatmine.apocalypse.survivors;

import java.util.ArrayDeque;
import java.util.Comparator;
import java.util.HashMap;
import java.util.PriorityQueue;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.util.BoundingBox;

/** Short, cardinal walks for Mannequins, which have no Paper mob pathfinder. */
final class EscortRoute {
    record Step(int x, double y, int z) {
        static Step at(Location l) { return new Step(l.getBlockX(), l.getY(), l.getBlockZ()); }
        int distance(Step other) {
            return Math.abs(x-other.x) + Math.abs(z-other.z);
        }
        int estimate(Step goal) {
            return Math.max(distance(goal), (int)Math.ceil(Math.abs(y-goal.y)));
        }
    }

    interface Floor {
        Step next(Step from, int x, int z);
    }

    private record Node(Step step, Node parent, int cost, int estimate) {}
    private static final int[][] DIRECTIONS = {{1,0},{0,1},{-1,0},{0,-1}};
    private static final int BUDGET = 640;

    static ArrayDeque<Step> find(Step start, Step goal, Floor floor) {
        var queue = new PriorityQueue<Node>(Comparator.comparingInt((Node n) -> n.cost + n.estimate)
                .thenComparingInt(Node::estimate));
        var costs = new HashMap<Step,Integer>();
        Node best = new Node(start, null, 0, start.estimate(goal));
        queue.add(best);
        costs.put(start, 0);
        for (int i=0; i<BUDGET && !queue.isEmpty(); i++) {
            Node n = queue.remove();
            if (n.cost != costs.get(n.step)) continue;
            if (n.estimate < best.estimate) best = n;
            if (n.step.distance(goal)==0 && Math.abs(n.step.y-goal.y)<.6) {
                best = n;
                break;
            }
            for (int[] d : DIRECTIONS) {
                Step next = floor.next(n.step, n.step.x+d[0], n.step.z+d[1]);
                if (next == null || costs.getOrDefault(next, Integer.MAX_VALUE) <= n.cost+1) continue;
                costs.put(next, n.cost+1);
                queue.add(new Node(next,n,n.cost+1,next.estimate(goal)));
            }
        }
        var result = new ArrayDeque<Step>();
        // Stop one reachable tile short of the player. A wall invalidates that last edge.
        if (best.parent != null && best.step.distance(goal)==0 && Math.abs(best.step.y-goal.y)<.6
                && Math.abs(best.parent.step.y-goal.y)<.6) best = best.parent;
        for (Node n=best; n.parent!=null; n=n.parent) result.addFirst(n.step);
        return result;
    }

    /** Collision boxes are block-local. Only read loaded columns, and discard this cache after one search. */
    static final class Terrain implements Floor {
        private record Cell(int x, int y, int z) {}
        private final HashMap<Cell, BoundingBox[]> cache = new HashMap<>();
        private static final BoundingBox[] EMPTY = {};
        private static final BoundingBox[] BLOCKED = {new BoundingBox(0,0,0,1,1,1)};
        private final World world;

        Terrain(World world) { this.world = world; }

        private BoundingBox[] shapes(int x, int y, int z) {
            return cache.computeIfAbsent(new Cell(x,y,z), cell -> {
                if (y<world.getMinHeight() || y>=world.getMaxHeight() || !world.isChunkLoaded(x>>4,z>>4))
                    return BLOCKED;
                var block = world.getBlockAt(x,y,z);
                Material type = block.getType();
                if (type.isAir()) return EMPTY;
                if (block.isLiquid() || type==Material.FIRE || type==Material.SOUL_FIRE || type==Material.LAVA
                        || type==Material.MAGMA_BLOCK || type==Material.CACTUS || type==Material.CAMPFIRE
                        || type==Material.SOUL_CAMPFIRE || type==Material.POWDER_SNOW) return HAZARD;
                return block.getCollisionShape().getBoundingBoxes().toArray(BoundingBox[]::new);
            });
        }
        private static final BoundingBox[] HAZARD = {new BoundingBox(0,0,0,1,1,1)};

        @Override public Step next(Step from, int x, int z) {
            if (!world.isChunkLoaded(x>>4,z>>4)) return null;
            int base = (int)Math.floor(from.y);
            double y = Double.NEGATIVE_INFINITY;
            for (int b=base-2; b<=base+1; b++) {
                var boxes = shapes(x,b,z);
                if (boxes==HAZARD || boxes==BLOCKED) continue;
                for (var box : boxes) {
                    double top = b+box.getMaxY();
                    if (top<=from.y+1 && top>y && box.getMinX()<=.5 && box.getMaxX()>=.5
                            && box.getMinZ()<=.5 && box.getMaxZ()>=.5) y=top;
                }
            }
            if (y<from.y-1 || !clear(x+.5,z+.5,x+.5,z+.5,y,y+1.8)) return null;
            // Sweep both sides of the shared edge, including thin doors, panes and fence posts.
            double high = Math.max(y,from.y);
            if (!clear(from.x+.5,from.z+.5,x+.5,z+.5,high,high+1.8)) return null;
            return new Step(x,y,z);
        }

        boolean clear(double x1, double z1, double x2, double z2, double low, double high) {
            double left=Math.min(x1,x2)-.3, right=Math.max(x1,x2)+.3;
            double back=Math.min(z1,z2)-.3, front=Math.max(z1,z2)+.3;
            for (int x=(int)Math.floor(left); x<right; x++)
                for (int z=(int)Math.floor(back); z<front; z++)
                    for (int y=(int)Math.floor(low)-1; y<high; y++)
                        for (var box : shapes(x,y,z))
                            if (box.getMaxX()+x>left && box.getMinX()+x<right && box.getMaxZ()+z>back
                                    && box.getMinZ()+z<front && box.getMaxY()+y>low && box.getMinY()+y<high)
                                return false;
            return true;
        }
    }
}
