package net.satisfy.vinery.fabric.config;

import net.satisfy.vinery.core.Vinery;
import net.satisfy.foundation.client.gui.LetsDoConfigScreen;
import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import me.shedaniel.autoconfig.AutoConfig;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;

@Environment(EnvType.CLIENT)
public class ModMenu implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return parent -> new LetsDoConfigScreen(parent, Vinery.MOD_ID, screen -> AutoConfig.getConfigScreen(VineryFabricConfig.class, screen).get());
    }
}
