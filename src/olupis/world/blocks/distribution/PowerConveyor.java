package olupis.world.blocks.distribution;

import mindustry.gen.*;
import mindustry.world.meta.*;

public class PowerConveyor extends VaraintConveryor {
    public float poweredSpeed = 1f, unpoweredSpeed = 0.5f, displayedSpeedPowered = displayedSpeed;
    /*Minimum fraction of power satisfaction (or stored power, if buffered) before we're considered unpowered*/
    public float powerRequired = 20f / 60f;

    public PowerConveyor(String name){
        super(name);
        speed = unpoweredSpeed;
    }

    @Override
    public void setStats(){
        super.setStats();
        //how much of the power can be missing while still running at powered speed
        stats.add(new Stat("olupis-powerforgiveness", StatCat.power), (1f - powerRequired) * 100f, StatUnit.percent);
        stats.add(new Stat("olupis-itemsmovedpowered", StatCat.items), displayedSpeedPowered, StatUnit.itemsSecond);
    }

    public class PowerConveyorBuild extends ConveyorBuild {
        /** This building's own speed. Conveyor reads the shared block field {@code speed}, so it is set from this before every use. */
        public float currentSpeed = unpoweredSpeed;

        public float powerLevel(){
            return power.status * (consPower.buffered ? consPower.capacity : 1f);
        }

        @Override
        public void updateTile(){
            currentSpeed = powerLevel() <= powerRequired ? unpoweredSpeed : poweredSpeed;
            speed = currentSpeed;
            super.updateTile();
        }

        @Override
        public void draw(){
            speed = currentSpeed;
            super.draw();
        }

        @Override
        public void unitOn(Unit unit){
            speed = currentSpeed;
            super.unitOn(unit);
        }

        @Override
        public BlockStatus status(){
            float pwr = powerLevel();
            if (pwr >= powerRequired && pwr != 1 ) return BlockStatus.noOutput;
            if (pwr >= powerRequired ) return BlockStatus.active;
            return BlockStatus.noInput;
        }
    }
}
