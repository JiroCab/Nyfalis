package olupis.world.blocks.misc;

import arc.graphics.g2d.TextureRegion;
import arc.util.Nullable;
import arc.util.Time;
import mindustry.content.Blocks;
import mindustry.gen.Building;
import mindustry.type.Item;
import mindustry.type.Liquid;
import mindustry.world.Block;
import mindustry.world.Tile;
import mindustry.world.meta.BuildVisibility;

import static mindustry.Vars.*;

/**
 * Invisible filler tile for a {@link ShapedBlock}. It finds its main tile by itself (nothing extra is
 * saved or sent over the network), passes damage, items and liquids to it, and removes itself if the
 * main tile is gone.
 */
public class ShapedPart extends Block{
    /** How often (ticks) a part checks its main tile still exists. */
    public float checkInterval = 10f;

    public ShapedPart(String name){
        super(name);
        size = 1;
        update = true;
        solid = true;
        destructible = true;
        breakable = true;
        rebuildable = false;
        replaceable = false;
        hasShadow = true;
        inEditor = false;
        targetable = true;
        drawCracks = false;
        buildVisibility = BuildVisibility.hidden;
        health = 1000;
        //safety net: if a part is ever taken apart by itself, it goes at once and the main tile refills it
        instantDeconstruct = true;
    }

    @Override
    public boolean isHidden(){
        return true;
    }

    public class PartBuild extends Building{
        /** Position of the main tile last time it was found. Not saved, found again after loading. */
        public int mainPos = -1;
        public float checkTimer = 0f;

        /** The main tile's building (the finished block, or its build scaffold), or null if it is gone. */
        @Nullable
        public Building main(){
            if(mainPos != -1){
                Building cached = world.build(mainPos);
                if(owns(cached)) return cached;
                mainPos = -1;
            }
            //search nearby tiles for a shaped block whose footprint covers this tile
            int r = maxReach();
            for(int dx = -r; dx <= r; dx++){
                for(int dy = -r; dy <= r; dy++){
                    if(dx == 0 && dy == 0) continue;
                    Building other = world.build(tile.x + dx, tile.y + dy);
                    if(other != null && other.tile.x == tile.x + dx && other.tile.y == tile.y + dy && owns(other)){
                        mainPos = other.tile.pos();
                        return other;
                    }
                }
            }
            return null;
        }

        boolean owns(@Nullable Building other){
            ShapedBlock shape = ShapedBlock.shapeOf(other);
            return shape != null && other.team == team && shape.covers(other.tile.x, other.tile.y, other.rotation, tile.x, tile.y);
        }

        @Override
        public void updateTile(){
            if(net.client()) return;
            if((checkTimer += Time.delta) >= checkInterval){
                checkTimer = 0f;
                if(main() == null) tile.setNet(Blocks.air);
            }
        }

        @Override
        public void onRemoved(){
            super.onRemoved();
            if(net.client()) return;
            //refill the gap next frame if the block itself is still standing
            if(main() instanceof ShapedBlock.ShapedBuild sb){
                arc.Core.app.post(() -> {
                    if(sb.isValid() && !((ShapedBlock)sb.block).placeParts(sb.tile, sb.team, sb.rotation)) sb.kill();
                });
            }
        }

        @Override
        public void draw(){
            //the main tile draws the whole shape
        }

        @Override
        public void damage(float damage){
            Building main = main();
            if(main != null) main.damage(damage);
        }

        @Override
        public float healthf(){
            Building main = main();
            return main != null ? main.healthf() : super.healthf();
        }

        @Override
        public boolean acceptItem(Building source, Item item){
            Building main = main();
            return main instanceof ShapedBlock.ShapedBuild && main.acceptItem(source, item);
        }

        @Override
        public void handleItem(Building source, Item item){
            Building main = main();
            if(main != null) main.handleItem(source, item);
        }

        @Override
        public int acceptStack(Item item, int amount, mindustry.gen.Teamc source){
            Building main = main();
            return main instanceof ShapedBlock.ShapedBuild ? main.acceptStack(item, amount, source) : 0;
        }

        @Override
        public boolean acceptLiquid(Building source, Liquid liquid){
            Building main = main();
            return main instanceof ShapedBlock.ShapedBuild && main.acceptLiquid(source, liquid);
        }

        @Override
        public void handleLiquid(Building source, Liquid liquid, float amount){
            Building main = main();
            if(main != null) main.handleLiquid(source, liquid, amount);
        }

        @Override
        public boolean canPickup(){
            return false;
        }

        @Override
        public String getDisplayName(){
            Building main = main();
            return main != null ? main.getDisplayName() : super.getDisplayName();
        }

        @Override
        public TextureRegion getDisplayIcon(){
            Building main = main();
            return main != null ? main.getDisplayIcon() : super.getDisplayIcon();
        }

        @Override
        public void tapped(){
            Building main = main();
            if(main != null) main.tapped();
        }
    }

    static int maxReach = -1;

    static int maxReach(){
        if(maxReach < 0){
            maxReach = 1;
            for(Block b : content.blocks()) if(b instanceof ShapedBlock s) maxReach = Math.max(maxReach, s.reach);
        }
        return maxReach;
    }
}
