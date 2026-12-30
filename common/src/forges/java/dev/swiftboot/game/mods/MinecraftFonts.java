package dev.swiftboot.game.mods;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.font.FontManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(Minecraft.class)
public interface MinecraftFonts {
    @Accessor("fontManager")
    FontManager swiftboot$fonts();
}
