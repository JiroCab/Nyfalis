package olupis.world.blocks.calyx.ineternal;

import arc.*;
import arc.graphics.g2d.*;
import arc.math.geom.*;
import arc.struct.*;
import mindustry.game.EventType.*;
import mindustry.graphics.*;
import mindustry.world.*;
import mindustry.world.blocks.environment.*;
import olupis.world.blocks.calyx.*;

import static mindustry.Vars.*;

/**
 * Floors are drawn into the floor cache one cache layer at a time (water, mud, ... normal). When a Calyx overlay sits on a floor from an
 * earlier layer (like mud) next to a floor from a later layer (like grass), the later floor's edges are drawn in its own pass, on top of
 * the Calyx mat, leaving bright lines along the tile borders. This redraws the Calyx on just those border tiles, above the floor cache.
 */
public class CalyxSeams{
    static final IntSet tiles = new IntSet();
    static final Rect view = new Rect();

    public static void load(){
        if(headless) return;
        Events.on(WorldLoadEvent.class, e -> rebuild());
        Events.on(TileOverlayChangeEvent.class, e -> around(e.tile));
        Events.on(TileFloorChangeEvent.class, e -> around(e.tile));
        Events.run(Trigger.draw, CalyxSeams::draw);
    }

    static void rebuild(){
        tiles.clear();
        for(Tile tile : world.tiles) check(tile);
    }

    static void around(Tile tile){
        if(tile == null || world.isGenerating()) return;
        for(int dx = -2; dx <= 2; dx++){
            for(int dy = -2; dy <= 2; dy++){
                Tile other = world.tile(tile.x + dx, tile.y + dy);
                if(other != null) check(other);
            }
        }
    }

    static void check(Tile tile){
        if(isSeam(tile)) tiles.add(tile.pos());
        else tiles.remove(tile.pos());
    }

    /** A Calyx overlay with a neighbour whose floor draws its edges later than this tile's floor */
    static boolean isSeam(Tile tile){
        if(!(tile.overlay() instanceof SpreadingOverlay || tile.overlay() instanceof SpreadingOre)) return false;
        //also redraw Calyx tiles next to a later-layer floor, since their edges reach one tile further at the corners
        for(int dx = -2; dx <= 2; dx++){
            for(int dy = -2; dy <= 2; dy++){
                Tile other = world.tile(tile.x + dx, tile.y + dy);
                if(other == null) continue;
                Floor f = other.floor();
                if(f.cacheLayer.id != tile.floor().cacheLayer.id && f.drawEdgeOut) return true;
            }
        }
        return false;
    }

    static void draw(){
        if(tiles.isEmpty() || !state.isGame()) return;
        Core.camera.bounds(view).grow(tilesize * 2f);

        Draw.z(Layer.floor + 0.1f);
        IntSet.IntSetIterator it = tiles.iterator();
        while(it.hasNext){
            Tile tile = world.tile(it.next());
            if(tile == null || !view.contains(tile.worldx(), tile.worldy())) continue;
            tile.overlay().drawBase(tile);
        }
        Draw.reset();
    }
}
