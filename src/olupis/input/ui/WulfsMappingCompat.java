package olupis.input.ui;

import arc.scene.ui.layout.*;
import arc.util.*;

import java.lang.reflect.*;

import static mindustry.Vars.*;

/** Lets the Nyfalis editor tools share the editor with the standalone Wulfs Mapping Editor mod, when it's installed.
 * Both park the vanilla tool on "pick" while one of their tools is on, so only one of them may be on at a time. */
public class WulfsMappingCompat{
    static boolean looked;
    static @Nullable Field activeField, panelField;
    static @Nullable Method select;
    static @Nullable Class<?> toolClass;

    static boolean load(){
        if(!looked){
            looked = true;
            try{
                if(mods.getMod("wulfs-mapping-editor") == null) return false;
                Class<?> hooks = Class.forName("wulfsmapping.Hooks", true, mods.mainLoader());
                toolClass = Class.forName("wulfsmapping.tools.WTool", true, mods.mainLoader());
                activeField = hooks.getDeclaredField("active");
                activeField.setAccessible(true);
                panelField = hooks.getDeclaredField("optionsPanel");
                panelField.setAccessible(true);
                select = hooks.getMethod("select", toolClass);
            }catch(Throwable e){
                Log.warn("[Nyfalis] Wulfs Mapping Editor found but couldn't hook into it: @", e.toString());
                activeField = panelField = null;
                select = null;
            }
        }
        return activeField != null;
    }

    /** a Wulfs Mapping Editor tool is on */
    public static boolean toolActive(){
        if(!load()) return false;
        try{
            return activeField.get(null) != null;
        }catch(Throwable e){
            return false;
        }
    }

    /** turns off the Wulfs Mapping Editor tool, if one is on */
    public static void deselect(){
        if(!toolActive() || select == null) return;
        try{
            select.invoke(null, (Object)null);
        }catch(Throwable ignored){
        }
    }

    /** its options panel, when it's showing in the editor's top left corner */
    public static @Nullable Table visiblePanel(){
        if(!load() || panelField == null) return null;
        try{
            Table t = (Table)panelField.get(null);
            return t != null && t.visible && t.parent != null ? t : null;
        }catch(Throwable e){
            return null;
        }
    }
}
