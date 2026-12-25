package olupis.world.blocks.turret;

import arc.scene.style.*;
import arc.scene.ui.*;
import arc.scene.ui.layout.*;
import arc.struct.*;
import arc.util.*;
import arc.util.io.*;
import mindustry.*;
import mindustry.entities.*;
import mindustry.gen.*;
import mindustry.ui.*;
import olupis.world.*;
import olupis.world.blocks.turret.LineOfSightItemTurret.*;
import olupis.world.blocks.turret.NyfalisItemTurret.*;
import olupis.world.blocks.turret.TurretModes.*;
import olupis.world.interfaces.*;

import static olupis.world.NyfWorldFuckingHelper.renderConfigIndicator;

public class LineOfSightLiquidTurret extends  NyfalisLiquidTurret implements TurretModeable{
    public boolean angleCheck = false;

    public LineOfSightLiquidTurret(String name) {
        super(name);
        configurable = copyConfig = saveConfig = clearOnDoubleTap =  true;
        config(TurretMode.class, (LineOfSightLiquidTurretBuild build, TurretMode b )-> build.mode = b);
        configClear((LineOfSightLiquidTurretBuild build) -> build.mode = modes().first());
    }

    @Override
    public Seq<TurretMode> modes(){
        return TurretModes.modeTypes[1];
    }

    @Override
    public void setMode(Building build, TurretMode mode){
        if(build instanceof LineOfSightLiquidTurretBuild a) a.mode = mode;
    }

    public class LineOfSightLiquidTurretBuild extends NyfalisLiquidTurretBuild{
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
            return 4;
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
            if(revision == 3) read.bool();
            if(revision >= 4) mode = TurretModes.findMode(read.str(), modes());
        }

        @Override
        public void draw(){
            super.draw();
            if(mode != null)renderConfigIndicator(this, mode.icon.getRegion() );
        }
    }
}
