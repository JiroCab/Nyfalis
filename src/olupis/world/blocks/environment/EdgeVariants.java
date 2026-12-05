package olupis.world.blocks.environment;

import arc.*;
import arc.graphics.*;
import arc.graphics.g2d.*;
import arc.math.*;
import arc.math.geom.*;
import arc.struct.*;
import arc.util.*;
import mindustry.graphics.*;
import mindustry.graphics.MultiPacker.*;
import mindustry.world.blocks.environment.*;

import static mindustry.Vars.*;

/**
 * Lets a floor have several edge sprites, picked per tile, instead of vanilla's single "-edge" sheet.
 *
 * Sprites (same 3x3 layout as vanilla "-edge", one 32x32 cell per direction):
 *  - Hand-drawn: "floor-edge.png" is variant 1, then "floor-edge2.png", "floor-edge3.png", ...
 *  - Generated: if a floor has no hand-drawn "-edge", extra stencils "edge-stencil2.png", "edge-stencil3.png", ...
 *    (or per-floor "floor-edge-stencil2.png", ...) are multiplied with the floor texture like vanilla does,
 *    producing generated "-edge2", "-edge3", ... for every Nyfalis floor.
 *
 * Floors opt in by overriding edges(x, y), load() and createIcons(); see NyfalisFloor.
 */
public class EdgeVariants{
    /** Stops looking for "-edgeN" past this. */
    public static final int maxVariants = 16;
    /** Salt so edge variants don't line up with the floor's own variant pick. */
    public static final long salt = 0x5EED_ED6EL;

    private static final ObjectMap<Floor, TextureRegion[][][]> cache = new ObjectMap<>();
    private static final TextureRegion[][][] none = {};

    /** Returns the edge sheet to draw on the tile at (x, y), or null to use the vanilla one. */
    public static @Nullable TextureRegion[][] get(Floor floor, int x, int y){
        Floor group = floor.blendGroup.asFloor();
        TextureRegion[][][] extra = cache.get(group);
        if(extra == null){
            extra = find(group.name);
            cache.put(group, extra);
        }
        if(extra.length == 0) return null;
        int pick = Mathf.randomSeed(Point2.pack(x, y) ^ salt, 0, extra.length);
        return pick == 0 ? null : extra[pick - 1];
    }

    /** Call from Floor.load(), so a texture reload picks up new sprites. */
    public static void load(Floor floor){
        cache.remove(floor);
    }

    /** Number of edge variants a floor has (including the base "-edge"). */
    public static int count(Floor floor){
        get(floor, 0, 0);
        return cache.get(floor.blendGroup.asFloor()).length + 1;
    }

    static TextureRegion[][][] find(String name){
        Seq<TextureRegion[][]> out = new Seq<>();
        int size = (int)(tilesize / Draw.scl);
        for(int i = 2; i <= maxVariants; i++){
            if(!Core.atlas.has(name + "-edge" + i)) break;
            TextureRegion[][] split = Core.atlas.find(name + "-edge" + i).split(size, size);
            if(split.length != 3 || split[0].length != 3){
                Log.warn("[Nyfalis] @-edge@ must be a 3x3 sheet of 32x32 cells, skipping it.", name, i);
                continue;
            }
            out.add(split);
        }
        return out.isEmpty() ? none : out.toArray(TextureRegion[][].class);
    }

    /**
     * Call from Floor.createIcons() after super. Generates "-edgeN" from stencil variants, unless the floor has a hand-drawn "-edge".
     * @param handDrawn whether the atlas had "name-edge" before super.createIcons() ran
     */
    public static void createIcons(Floor floor, MultiPacker packer, boolean handDrawn){
        //a hand-drawn base edge means the artist owns this floor's edges; don't mix in generated ones
        if(handDrawn || floor.blendGroup != floor || floor.icons().length == 0) return;

        PixmapRegion image = null;
        for(int i = 2; i <= maxVariants; i++){
            if(Core.atlas.has(floor.name + "-edge" + i)) continue;
            String stencil = Core.atlas.has(floor.name + "-edge-stencil" + i) ? floor.name + "-edge-stencil" + i : "olupis-edge-stencil" + i;
            if(!Core.atlas.has(stencil)) break;

            if(image == null) image = packer.get(floor.icons()[0]);
            PixmapRegion edge = packer.get(Core.atlas.find(stencil));
            Pixmap result = new Pixmap(edge.width, edge.height);
            for(int x = 0; x < edge.width; x++){
                for(int y = 0; y < edge.height; y++){
                    result.set(x, y, Color.muli(edge.get(x, y), image.get(x % image.width, y % image.height)));
                }
            }
            packer.add(PageType.environment, floor.name + "-edge" + i, result);
            result.dispose();
        }
    }
}
