package olupis.world.ai;

import arc.math.*;
import arc.math.geom.*;
import arc.util.*;
import mindustry.ai.types.CommandAI;
import mindustry.ai.types.GroundAI;
import mindustry.entities.UnitSorts;
import mindustry.entities.Units;
import mindustry.gen.Teamc;
import mindustry.world.*;
import olupis.world.entities.units.NyfalisUnitType;

import static mindustry.Vars.*;

public class NyfalisGroundAi extends GroundAI {
    public boolean shouldCircle = false, shouldCharge = false;
    public float circleDistance = 75f;
    /** How far ahead (world units) circling units check for walls before they switch to pathfinding */
    public float circleLookAhead = tilesize * 3f;
    private final Vec2 pathDest = new Vec2(), pathOut = new Vec2();

    @Override
    public void updateUnit() {
        if (unit.type instanceof NyfalisUnitType unt && unt.alwaysBoosts) {
            unit.updateBoosting(true);
        }
        if (unit.controller() instanceof CommandAI ai) {
            ai.defaultBehavior();
            if (unit.type instanceof NyfalisUnitType unt) {
                if (unt.idleFaceTargets) {
                    if (ai.targetPos != null && unit.within(ai.targetPos, (unit.type.range - 10f) * 0.9f))
                        unit.lookAt(ai.targetPos);
                    else if(ai.targetPos == null) {
                        if (target != null) unit.lookAt(target);
                        else {
                            Teamc enmy = Units.bestTarget(unit.team, unit.x, unit.y(), unt.range, e -> !e.dead() && (e.isGrounded() || unit.type.targetAir) && (!e.isGrounded() || unit.type.targetGround), b -> unit.type.targetGround, UnitSorts.closest);
                            if (enmy != null) unit.lookAt(enmy);
                        }
                    }
                }
            }
            if(shouldCharge && ai.targetPos != null){
                //follow the path instead of driving straight at the target through walls
                if(controlPath.getPathPosition(unit, pathDest.set(ai.targetPos), pathOut, null)){
                    moveTo(pathOut, 0f, 0f);
                }
            }
            if(shouldCircle) {
                if (ai.attackTarget != null) {
                    target = ai.attackTarget;
                    circleAttack(circleDistance);
                }
            }
        } else super.updateUnit();
    }

    /** Vanilla circling, except ground units pathfind towards the target when a wall is in the way */
    @Override
    public void circleAttack(float circleLength){
        if(target == null) return;

        vec.set(target).sub(unit);
        float diff = Angles.angleDist(unit.angleTo(target), unit.rotation());

        if(diff > 70f && vec.len() < circleLength){
            vec.setAngle(unit.vel().angle());
        }else if(unit.type.omniMovement){
            vec.setAngle(Angles.moveToward(unit.vel().angle(), vec.angle(), 6f));
        }

        Tmp.v3.set(vec).setLength(circleLookAhead).add(unit);
        Tile ahead = world.tileWorld(Tmp.v3.x, Tmp.v3.y);

        if(ahead == null || !unit.canPass(ahead.x, ahead.y)){
            if(controlPath.getPathPosition(unit, pathDest.set(target.getX(), target.getY()), pathOut, null)){
                moveTo(pathOut, 0f, 0f);
            }
            return;
        }

        unit.movePref(vec.setLength(prefSpeed()));
    }
}
