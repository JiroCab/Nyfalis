package olupis.world.blocks.turret;

import arc.scene.ui.layout.*;
import arc.struct.*;
import arc.util.*;
import arc.util.io.*;
import mindustry.entities.*;
import mindustry.gen.*;
import olupis.world.*;
import olupis.world.blocks.turret.TurretModes.*;
import olupis.world.interfaces.*;

import java.util.*;

import static olupis.world.NyfWorldFuckingHelper.renderConfigIndicator;

public class LineOfSightItemTurret extends  NyfalisItemTurret implements TurretModeable{
    public boolean angleCheck = false;
    public LineOfSightItemTurret(String name){
        super(name);

        configurable = copyConfig = saveConfig = clearOnDoubleTap =  true;
        config(TurretMode.class, (LineOfSightTurretBuild build, TurretMode b )-> build.mode = b);
        configClear((LineOfSightTurretBuild build) -> build.mode = modes().first());

    }

    @Override
    public Seq<TurretMode> modes(){
        return TurretModes.modeTypes[1];
    }

    @Override
    public void setMode(Building build, TurretMode mode){
        if(build instanceof LineOfSightTurretBuild a) a.mode = mode;
    }

    public class LineOfSightTurretBuild extends NyfalisItemTurretBuild{
        public TurretMode mode = modes().first();

        @Override
        public void placed(){
            super.placed();
        }

        @Override
        protected Posc findEnemy(float range){
            if(!angleCheck) return super.findEnemy(range);
            if(mode == modes().first()) return super.findEnemy(range);

            if(targetAir && !targetGround){
                return Units.bestEnemy(team, x, y, range, e -> !e.dead() && !e.isGrounded() &&  unitFilter.get(e) && !NyfWorldFuckingHelper.rayCheck(this, e, b -> b.solid), unitSort);
            }else{
                var ammo = peekAmmo();
                boolean buildings = targetGround && targetBlocks && (ammo == null || ammo.targetBlocks), missiles = ammo == null || ammo.targetMissiles;
                return Units.bestTarget(team, x, y, range,
                e -> !NyfWorldFuckingHelper.rayCheck(this, e, b -> b.solid) && !e.dead() && unitFilter.get(e) && (e.isGrounded() || targetAir) && (!e.isGrounded() || targetGround) && (missiles || !(e instanceof TimedKillc)),
                b -> buildings && buildingFilter.get(b), unitSort);
            }
        }

        @Override
        public void buildConfiguration(Table table){
            TurretModes.drawTables(table, modes(), this, mode);
        }

        @Override
        public Object config(){
            return mode.name;
        }

        @Override
        public byte version(){
            return 5;
        }

        @Override
        public void write(Writes write){
            super.write(write);
            write.str(mode != null ? mode.name : "");
        }

        @Override
        public void read(Reads read, byte revision){
            super.read(read, revision);
            //the flag was added in revision 3 and has been written ever since
            if(revision == 3 || revision == 4) read.bool();
            if(revision >= 5) mode = TurretModes.findMode(read.str(), modes());
        }

        @Override
        public void draw(){
            super.draw();
            if(mode != null)renderConfigIndicator(this, mode.icon.getRegion() );
        }
    }
}
