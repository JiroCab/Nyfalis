package olupis.world.blocks.misc;

import arc.Events;
import arc.graphics.g2d.Draw;
import arc.graphics.g2d.Lines;
import arc.math.Mathf;
import arc.math.geom.Point2;
import arc.util.Nullable;
import arc.util.Time;
import mindustry.content.Blocks;
import mindustry.content.Fx;
import mindustry.entities.Effect;
import mindustry.entities.Units;
import mindustry.entities.units.BuildPlan;
import mindustry.game.EventType.Trigger;
import mindustry.game.Team;
import mindustry.gen.Building;
import mindustry.gen.Call;
import mindustry.gen.Groups;
import mindustry.gen.Unit;
import mindustry.graphics.Pal;
import mindustry.type.Item;
import mindustry.type.Liquid;
import mindustry.world.Block;
import mindustry.world.Build;
import mindustry.world.Tile;
import mindustry.world.blocks.ConstructBlock.ConstructBuild;

import static mindustry.Vars.*;

/**
 * A block with any footprint (L shapes, T shapes, ...), not just size x size.
 *
 * How it works: Mindustry only knows square blocks, so the block itself is a 1x1 "main" tile and the
 * other tiles of the shape are filled with invisible {@link ShapedPart} tiles that pass damage,
 * items and liquids to the main tile.
 *
 * Shape: list the tiles in {@link #shape} as x,y offsets from the main tile, facing right (rotation 0).
 * Sprite: one image, centred on the main tile. Its size must be (2 * reach + 1) tiles on each side,
 * where reach is the furthest offset in the shape. Example: the L in NyfalisBlocks uses offsets up to 1,
 * so its sprite is 3x3 tiles (96x96 px), with empty corners left transparent.
 * Because the image is centred on the main tile, rotation, the build scaffold and the plan ghost all
 * line up with the shape for free.
 *
 * While being built (or taken apart) the main tile shows the whole shape as one scaffold. The part
 * tiles are reserved the moment building starts, and only the full sprite appears once it is done.
 */
public class ShapedBlock extends Block{
    /** Tiles of the shape as x,y pairs relative to the main tile, at rotation 0. 0,0 is added if missing. */
    public Point2[] shape = {new Point2(0, 0)};
    /** The invisible filler block. Shared by every shaped block. */
    public static ShapedPart partBlock;
    /** How often (ticks) the main tile checks its parts are all still there. */
    public float partCheckInterval = 20f;

    /** Furthest any part sits from the main tile. Set in init(). */
    public int reach = 0;

    private static boolean hooksAdded = false;
    private static final Point2 tmpPoint = new Point2();

    public ShapedBlock(String name){
        super(name);
        size = 1;
        update = true;
        solid = true;
        rotate = true;
        quickRotate = false;
        replaceable = false;
        destructible = true;
    }

    /** Sets the shape from flat x,y pairs, e.g. shape(0,-1, 0,0, 0,1, 1,-1). */
    public void shape(int... xy){
        boolean hasOrigin = false;
        for(int i = 0; i < xy.length; i += 2) if(xy[i] == 0 && xy[i + 1] == 0) hasOrigin = true;
        shape = new Point2[xy.length / 2 + (hasOrigin ? 0 : 1)];
        int j = 0;
        if(!hasOrigin) shape[j++] = new Point2(0, 0);
        for(int i = 0; i < xy.length; i += 2) shape[j++] = new Point2(xy[i], xy[i + 1]);
    }

    @Override
    public void init(){
        reach = 0;
        for(Point2 p : shape) reach = Math.max(reach, Math.max(Math.abs(p.x), Math.abs(p.y)));
        //draw the whole shape even when only part of it is on screen
        clipSize = Math.max(clipSize, (reach * 2 + 1) * tilesize * 1.5f);
        super.init();
        addHooks();
    }

    /** Offset p turned by rotation (0-3, counter-clockwise), written into out. */
    public static Point2 rotate(Point2 p, int rotation, Point2 out){
        switch(Mathf.mod(rotation, 4)){
            case 1 -> out.set(-p.y, p.x);
            case 2 -> out.set(-p.x, -p.y);
            case 3 -> out.set(p.y, -p.x);
            default -> out.set(p.x, p.y);
        }
        return out;
    }

    public interface PartCons{ void get(int x, int y); }

    /** Runs cons for each tile of the shape except the main tile. */
    public void eachPart(int x, int y, int rotation, PartCons cons){
        for(Point2 p : shape){
            if(p.x == 0 && p.y == 0) continue;
            rotate(p, rotation, tmpPoint);
            cons.get(x + tmpPoint.x, y + tmpPoint.y);
        }
    }

    /** True if world tile (tx, ty) is part of this shape placed at (x, y) with this rotation. */
    public boolean covers(int x, int y, int rotation, int tx, int ty){
        for(Point2 p : shape){
            rotate(p, rotation, tmpPoint);
            if(x + tmpPoint.x == tx && y + tmpPoint.y == ty) return true;
        }
        return false;
    }

    @Override
    public boolean canPlaceOn(Tile tile, Team team, int rotation){
        if(!super.canPlaceOn(tile, team, rotation)) return false;
        for(Point2 p : shape){
            if(p.x == 0 && p.y == 0) continue;
            rotate(p, rotation, tmpPoint);
            int wx = tile.x + tmpPoint.x, wy = tile.y + tmpPoint.y;
            Tile other = world.tile(wx, wy);
            if(other == null) return false;
            //already reserved for this exact block (e.g. re-checking a plan that is being built)
            if(other.build instanceof ShapedPart.PartBuild part && part.main() == tile.build && tile.build != null) continue;
            //only empty ground (or boulders) can take a part, same rules as any other block otherwise
            if(!Build.validPlaceIgnoreUnits(partBlock, team, wx, wy, 0, false, true)) return false;
            if(solid && Units.anyEntities(wx * tilesize - tilesize / 2f, wy * tilesize - tilesize / 2f, tilesize, tilesize)) return false;
        }
        return true;
    }

    @Override
    public void drawPlace(int x, int y, int rotation, boolean valid){
        super.drawPlace(x, y, rotation, valid);
        //outline every tile of the shape, not just the main one
        Draw.color(valid ? Pal.accent : Pal.remove);
        Lines.stroke(1f);
        for(Point2 p : shape){
            rotate(p, rotation, tmpPoint);
            Lines.rect((x + tmpPoint.x) * tilesize - tilesize / 2f, (y + tmpPoint.y) * tilesize - tilesize / 2f, tilesize, tilesize);
        }
        Draw.reset();
    }

    @Override
    public void placeBegan(Tile tile, Block previous, @Nullable Unit builder){
        super.placeBegan(tile, previous, builder);
        if(net.client() || tile.build == null) return;
        placeParts(tile, tile.team(), tile.build.rotation);
    }

    /** Fills every free tile of the shape with a part. Server side only. Returns false if a tile is taken. */
    public boolean placeParts(Tile origin, Team team, int rotation){
        boolean[] ok = {true};
        eachPart(origin.x, origin.y, rotation, (wx, wy) -> {
            Tile other = world.tile(wx, wy);
            if(other == null){
                ok[0] = false;
                return;
            }
            if(other.build instanceof ShapedPart.PartBuild){
                if(other.team() != team) Call.setTeam(other.build, team);
                return;
            }
            if(other.build == null && (other.block() == Blocks.air || other.block().alwaysReplace)){
                other.setNet(partBlock, team, 0);
            }else{
                ok[0] = false;
            }
        });
        return ok[0];
    }

    /** True if this building (main tile or its scaffold) owns shaped parts. */
    public static boolean isShapedMain(@Nullable Building build){
        if(build instanceof ShapedBuild) return true;
        return build instanceof ConstructBuild cb && cb.current instanceof ShapedBlock;
    }

    @Nullable
    public static ShapedBlock shapeOf(@Nullable Building build){
        if(build instanceof ShapedBuild s) return (ShapedBlock)s.block;
        if(build instanceof ConstructBuild cb && cb.current instanceof ShapedBlock s) return s;
        return null;
    }

    private static void addHooks(){
        if(hooksAdded) return;
        hooksAdded = true;
        //clicking "deconstruct" on a part tile takes apart the whole block from its main tile
        Events.run(Trigger.update, () -> {
            if(!state.isGame()) return;
            Groups.unit.each(u -> {
                if(!u.canBuild() || u.plans == null || u.plans.isEmpty()) return;
                for(BuildPlan plan : u.plans){
                    if(!plan.breaking) continue;
                    Tile t = world.tile(plan.x, plan.y);
                    if(t != null && t.build instanceof ShapedPart.PartBuild part){
                        Building main = part.main();
                        if(main != null){
                            plan.x = main.tile.x;
                            plan.y = main.tile.y;
                        }
                    }
                }
            });
        });
    }

    public class ShapedBuild extends Building{
        public float partTimer = 0f;

        @Override
        public void updateTile(){
            if(!net.client() && (partTimer += Time.delta) >= partCheckInterval){
                partTimer = 0f;
                //a part went missing: fill it back in, or fall apart if something else took the spot
                if(!placeParts(tile, team, rotation)) kill();
            }
        }

        //payload units can't lift it, the parts would be left behind
        @Override
        public boolean canPickup(){
            return false;
        }

        @Override
        public boolean acceptItem(Building source, Item item){
            return hasItems && items.get(item) < getMaximumAccepted(item);
        }

        @Override
        public boolean acceptLiquid(Building source, Liquid liquid){
            return hasLiquids && liquids.get(liquid) < liquidCapacity;
        }

        @Override
        public void onDestroyed(){
            super.onDestroyed();
            eachPart(tile.x, tile.y, rotation, (wx, wy) -> {
                float px = wx * tilesize, py = wy * tilesize;
                Fx.blockExplosionSmoke.at(px, py);
                Tile other = world.tile(wx, wy);
                if(other != null && !other.floor().solid && other.floor().hasSurface()) Effect.rubble(px, py, 1);
            });
        }
    }
}
