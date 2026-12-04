package olupis.world.blocks.calyx.ineternal;

import arc.math.*;
import arc.struct.*;
import mindustry.gen.*;
import mindustry.world.*;

import static mindustry.Vars.*;

/**
 * Which tiles are close enough to a living calyx building to count as "alive".
 * Rebuilt about once a second on the main thread by stamping a disk around every living calyx building into a coarse grid of cells,
 * so checking a tile is a single bit lookup, safe to do from the EnvUpdater thread.
 */
public class CalyxAliveMap{
    /** Cells are (1 << cellShift) tiles wide */
    public static final int cellShift = 2;

    /** Ranges (in tiles) that blocks asked for, registered during content init */
    private static final IntSeq ranges = new IntSeq();
    /** range in tiles -> alive cells; replaced as a whole on rebuild so other threads never see a half built map */
    private static volatile IntMap<Bits> maps = new IntMap<>();
    private static volatile int cellsWide;

    /** Registers a range in world units, call this during content init */
    public static void register(float range){
        int r = toTiles(range);
        if(!ranges.contains(r)) ranges.add(r);
    }

    public static boolean alive(Tile tile, float range){
        Bits bits = maps.get(toTiles(range));
        if(bits == null || tile == null) return false;
        return bits.get((tile.y >> cellShift) * cellsWide + (tile.x >> cellShift));
    }

    public static void rebuild(){
        if(world == null || world.isGenerating() || world.width() <= 0) return;

        int cw = (world.width() >> cellShift) + 1, ch = (world.height() >> cellShift) + 1;
        Bits sources = new Bits(cw * ch);
        boolean[] any = {false};

        Groups.build.each(b -> {
            if(!b.dead && b instanceof Calyxian c && c.isAlive()){
                sources.set((b.tileY() >> cellShift) * cw + (b.tileX() >> cellShift));
                any[0] = true;
            }
        });

        IntMap<Bits> out = new IntMap<>();
        for(int ri = 0; ri < ranges.size; ri++){
            int range = ranges.get(ri);
            Bits bits = new Bits(cw * ch);

            if(any[0]){
                //+1 cell so tiles at the far side of a cell are not cut off
                int rc = (range >> cellShift) + 1, rc2 = rc * rc;
                for(int s = sources.nextSetBit(0); s != -1; s = sources.nextSetBit(s + 1)){
                    int sx = s % cw, sy = s / cw;
                    for(int dy = -rc; dy <= rc; dy++){
                        int cy = sy + dy;
                        if(cy < 0 || cy >= ch) continue;
                        for(int dx = -rc; dx <= rc; dx++){
                            int cx = sx + dx;
                            if(cx < 0 || cx >= cw || dx * dx + dy * dy > rc2) continue;
                            bits.set(cy * cw + cx);
                        }
                    }
                }
            }
            out.put(range, bits);
        }

        IntMap<Bits> old = maps;
        boolean sameSize = cellsWide == cw;
        cellsWide = cw;
        maps = out;

        //floors and overlays are baked into the floor cache, so redraw the cells whose alive state changed or they keep their old tint
        if(headless || renderer == null || renderer.blocks == null) return;
        Bits changed = new Bits(cw * ch);
        for(IntMap.Entry<Bits> e : out){
            Bits prev = sameSize ? old.get(e.key) : null;
            for(int c = 0; c < cw * ch; c++){
                if(e.value.get(c) != (prev != null && prev.get(c))) changed.set(c);
            }
        }
        int size = 1 << cellShift;
        for(int c = changed.nextSetBit(0); c != -1; c = changed.nextSetBit(c + 1)){
            int tx = (c % cw) << cellShift, ty = (c / cw) << cellShift;
            for(int y = ty; y < ty + size; y++){
                for(int x = tx; x < tx + size; x++){
                    if(world.tile(x, y) != null) renderer.blocks.floor.recacheTile(x, y);
                }
            }
        }
    }

    public static void clear(){
        maps = new IntMap<>();
    }

    static int toTiles(float range){
        return Math.max(1, Mathf.ceil(range / tilesize));
    }
}
