package olupis.world.blocks.defence;

import arc.math.*;
import arc.struct.*;
import mindustry.entities.*;
import mindustry.world.blocks.defense.*;
import mindustry.world.meta.*;
import olupis.world.entities.*;

public class GenericMine extends ShockMine{
    public float cooldownUpdateMax = 20f,  cooldownUpdateMin  = 5f, detectionRange = -1;

    public GenericMine(String name){
        super(name);
        if(bullet != null && detectionRange > 0) detectionRange = bullet.splashDamageRadius;
    }

    @Override
    public void setStats(){
        super.setStats();
        stats.remove(Stat.damage);

        stats.add(Stat.damage, NyfalisStats.ammoWithInfo(ObjectMap.of(this, bullet), this));

    }

    public class GenericMineBuild extends ShockMineBuild{

        @Override
        public void update(){
            super.update();

            //slower
            if(enabled && timer(timerDamage, cooldown + Mathf.range(cooldownUpdateMin, cooldownUpdateMax))){
                if(Units.closestEnemy(this.team, x, y, detectionRange, u ->!(u.dead)) != null) {
                    triggered();
                    damage(tileDamage);
                }
            }
        }
    }

}
