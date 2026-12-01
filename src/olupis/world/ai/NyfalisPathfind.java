package olupis.world.ai;

import arc.struct.*;
import mindustry.ai.*;
import mindustry.ai.Pathfinder.*;
import mindustry.gen.*;
import mindustry.type.*;

import static mindustry.Vars.*;

public class NyfalisPathfind {
    static final int impassable = -1;
    /** Very expensive but not impassable, same scale as vanilla's deep water penalty. Big values overflow once summed over a long path */
    private static final int wallImpassableCap = 7000;

    public static final Pathfinder.PathCost
        costLeggedNaval =(team, tile) ->
            PathTile.legSolid(tile) ? impassable : 1 +
                (PathTile.solid(tile) ? 3 : 0) +
                (PathTile.nearLegSolid(tile) ? 3 : 0),

        //Ground-like, but can cross shallow liquids more easily and is blocked by terrain walls
        costSnek =(team, tile) ->
        (PathTile.legSolid(tile) ||
            //own team or neutral solid blocks are impassable, enemy blocks get broken through like vanilla ground units
            (PathTile.solid(tile) && ((PathTile.team(tile) == team && !PathTile.teamPassable(tile)) || PathTile.team(tile) == 0))) ? impassable : 1 +
        PathTile.health(tile) * 5 +
        (PathTile.nearSolid(tile) ? 2 : 0) +
        (PathTile.liquid(tile) ? 2 : 0) +
        (PathTile.nearLiquid(tile) ? 1 : 0) +
        (PathTile.nearLegSolid(tile) ? 3 : 0),

        costPreferNaval =(team, tile) ->
            //impassable same-team neutral block
            (PathTile.solid(tile) && ((PathTile.team(tile) == team && !PathTile.teamPassable(tile)) || PathTile.team(tile) == 0)) ? impassable :  1 +
            //impassable synthetic enemy block
            ((PathTile.team(tile) != team && PathTile.team(tile) != 0) && PathTile.solid(tile) ? wallImpassableCap : 0) +
                PathTile.health(tile) * 5 +
                (!PathTile.liquid(tile) ? 2 : 0) +
                (!PathTile.nearLiquid(tile) ? 1 : 0) +
                (PathTile.nearGround(tile) || PathTile.nearSolid(tile) ? 6 : 0),

        //Sameish as legged but prefers open blocks & cant walk on terrain
        costPreferTrackedNaval =(team, tile) ->
            //not legged units
            (PathTile.solid(tile) && ((PathTile.team(tile) == team && !PathTile.teamPassable(tile)) || PathTile.team(tile) == 0)) ? impassable :
            (PathTile.legSolid(tile)) ? impassable : 1 +

            (PathTile.solid(tile) && PathTile.team(tile) != team? 0 : 3)+
                PathTile.health(tile) * 5 +
                (!PathTile.solid(tile) ? 3 : 0) +
                (!PathTile.nearSolid(tile) ? 2 : 0) +
                (!PathTile.liquid(tile) ? 2 : 0) +
                (!PathTile.nearLiquid(tile) ? 1 : 0) +
                (PathTile.nearLegSolid(tile) ? 3 : 0),

        costPreferLeggedNaval =(team, tile) ->
            PathTile.legSolid(tile) ? wallImpassableCap : 1 +
                PathTile.health(tile) * 5 +
                (!PathTile.liquid(tile) ? 2 : 0) +
                (!PathTile.nearLiquid(tile) ? 1 : 0) +
                (PathTile.nearLegSolid(tile) ? 3 : 0)
    ;

    public static final Seq<PathCost> nyfCostTypes = Seq.with(
            costLeggedNaval, costPreferLeggedNaval, costPreferNaval, costPreferTrackedNaval, costSnek
    );

    /** Costs to add to the flowfield pathfinder, most important first. It only has room for {@link Pathfinder#maxCosts} cost types in total (2 free in vanilla) */
    public static final Seq<PathCost> flowfieldPriority = Seq.with(
            costSnek, costLeggedNaval, costPreferNaval, costPreferTrackedNaval
    );

    /** Registers the costs with the command pathfinder and, as far as there is room, the flowfield pathfinder (used by wave/enemy AI). Call before units load */
    public static void load(){
        ControlPathfinder.costTypes.addAll(nyfCostTypes);

        for(PathCost cost : flowfieldPriority){
            if(Pathfinder.costTypes.size >= Pathfinder.maxCosts) break;
            Pathfinder.costTypes.add(cost);
        }
    }

    /** Makes units with a Nyfalis path cost also use it for flowfields. Call after units load, before they init */
    public static void assignFlowfields(){
        for(UnitType unit : content.units()){
            //units whose cost didn't fit keep the vanilla flowfield for their movement type
            int index = unit.pathCost == null ? -1 : Pathfinder.costTypes.indexOf(unit.pathCost);
            if(unit.flowfieldPathType == -1 && index != -1 && nyfCostTypes.contains(unit.pathCost)){
                unit.flowfieldPathType = index;
            }
        }
    }




}
