package olupis.world.planets;

import arc.math.*;
import arc.struct.*;
import arc.util.*;
import mindustry.content.*;
import mindustry.world.*;
import mindustry.world.blocks.environment.*;

import static olupis.content.NyfalisBlocks.*;
import static olupis.content.NyfalisSectors.*;

/** World gen helpers shared by the Nyfalis, Seredris and Vorgin planet generators. */
public class NyfalisGenUtils{

    /**
     * Returns the liquid floor that matches a land floor, so rivers and lakes keep the look of the
     * ground they cut through (sand -> sand water, moss -> algae water, spore moss -> tainted water...).
     * @param deep return the deep variant where one exists
     * @param requireWater if false, dirt-like floors turn into mud instead of water
     * @param fallback used for floors with no specific match
     */
    public static Floor waterFor(Block floor, boolean deep, boolean requireWater, Block fallback){
        //shallow liquids already are water, leave them be
        if(!deep && floor.asFloor().isLiquid) return floor.asFloor();

        Block out;
        if(floor == Blocks.taintedWater || floor == Blocks.deepTaintedWater || floor == Blocks.darksandTaintedWater
            || floor == Blocks.sporeMoss || floor == Blocks.moss) out = deep ? Blocks.deepTaintedWater : Blocks.darksandTaintedWater;
        else if(floor == Blocks.sand || floor == Blocks.salt || floor == Blocks.sandWater) out = deep ? Blocks.deepwater : Blocks.sandWater;
        else if(floor == Blocks.darksand || floor == Blocks.darksandWater) out = deep ? Blocks.deepwater : Blocks.darksandWater;
        else if(floor == Blocks.dirt || floor == hardenMud || floor == frozenMud || floor == mossyDirt || floor == Blocks.mud) out = deep ? Blocks.deepwater : requireWater ? Blocks.water : Blocks.mud;
        else if(mossGreenAll.contains(floor) || floor == algaeWater) out = deep ? algaeWaterDeep : algaeWater;
        else if(mossYellow.contains(floor)) out = deep ? Blocks.deepwater : yellowMossyWater;
        else if(floor == lumaGrass || floor == lumaGrassWater) out = deep ? Blocks.deepwater : lumaGrassWater;
        else if(floor == pinkGrass || floor == pinkGrassWater) out = deep ? Blocks.deepwater : pinkGrassWater;
        else if(floor == redSand || floor == redSandWater || floor == redSandSnow) out = deep ? Blocks.deepwater : redSandWater;
        else out = deep ? Blocks.deepwater : fallback;
        return out.asFloor();
    }

    /** Carves a river of radius {@code rad} along a path, turning floors into their matching water. Skips tiles near (endX, endY), usually the core. */
    public static void carveLiquidPath(Tiles tiles, Seq<Tile> path, int endX, int endY, int rad, Block fallback){
        int avoid = 2 + rad;
        path.each(t -> {
            if(Mathf.dst2(t.x, t.y, endX, endY) <= avoid * avoid) return;

            for(int x = -rad; x <= rad; x++){
                for(int y = -rad; y <= rad; y++){
                    int wx = t.x + x, wy = t.y + y;
                    if(Structs.inBounds(wx, wy, tiles.width, tiles.height) && Mathf.within(x, y, rad)){
                        Tile other = tiles.getn(wx, wy);
                        other.setBlock(Blocks.air);
                        if(Mathf.within(x, y, rad - 1) && !other.floor().isLiquid){
                            other.setFloor(waterFor(other.floor(), false, true, fallback));
                        }
                    }
                }
            }
        });
    }
}
